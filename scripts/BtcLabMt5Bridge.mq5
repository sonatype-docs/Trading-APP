//+------------------------------------------------------------------+
//|                                              BtcLabMt5Bridge.mq5 |
//|     Exports live MT5 state to JSON & executes local bridge cmds  |
//+------------------------------------------------------------------+
#property copyright "BTC Lab"
#property version   "1.01"
#property strict

#include <Trade\Trade.mqh>

input int InpTimerMs = 500; // Poll interval (ms)

CTrade trade;
string stateFile = "btc_lab_mt5_state.json";
string stateTmp  = "btc_lab_mt5_state.tmp";
string cmdFile   = "btc_lab_mt5_cmd.json";
string resFile   = "btc_lab_mt5_cmd_result.json";
datetime lastCandleCheck = 0;
datetime lastCandleExport[5];

// Read-only, broker-sourced completed M1 candles for the five app markets.
// The active bridge HTTP server accepts these files before any fallback source.
void WriteFundingPipsM1Snapshots()
{
   if(TimeLocal() - lastCandleCheck < 5) return;
   lastCandleCheck = TimeLocal();
   if(AccountInfoString(ACCOUNT_SERVER) != "FundingPips-SIM1") return;
   int offsetHours = (int)MathRound((double)(TimeCurrent() - TimeGMT()) / 3600.0);
   if(offsetHours != 2 && offsetHours != 3) return;
   string names[5] = {"BTCUSD", "XAUUSD", "XAGUSD", "NDX100", "SPX500"};
   for(int s = 0; s < 5; s++)
   {
      string symbol = names[s];
      if(!SymbolSelect(symbol, true)) continue;
      MqlRates rates[];
      int copied = CopyRates(symbol, PERIOD_M1, 0, 1501, rates);
      if(copied < 2) continue;
      int digits = (int)SymbolInfoInteger(symbol, SYMBOL_DIGITS);
      MqlRates live = rates[copied - 1];
      string liveFile = "btc_lab_mt5_live_" + symbol + ".json";
      string liveTmp = liveFile + ".tmp";
      int liveFh = FileOpen(liveTmp, FILE_WRITE | FILE_TXT | FILE_ANSI);
      if(liveFh != INVALID_HANDLE)
      {
         FileWriteString(liveFh, StringFormat("{\"openMs\":%I64d,\"open\":%s,\"high\":%s,\"low\":%s,\"close\":%s,\"volume\":%I64d}",
            ((long)live.time - offsetHours * 3600) * 1000,
            DoubleToString(live.open, digits), DoubleToString(live.high, digits),
            DoubleToString(live.low, digits), DoubleToString(live.close, digits), live.tick_volume));
         FileClose(liveFh);
         FileMove(liveTmp, 0, liveFile, FILE_REWRITE);
      }
      datetime latestClosed = rates[copied - 2].time;
      if(latestClosed <= lastCandleExport[s]) continue;
      string file = "btc_lab_mt5_candles_" + symbol + ".json";
      string tmp = file + ".tmp";
      int fh = FileOpen(tmp, FILE_WRITE | FILE_TXT | FILE_ANSI);
      if(fh == INVALID_HANDLE) continue;
      string payload = StringFormat("{\"server\":\"FundingPips-SIM1\",\"symbol\":\"%s\",\"offsetHours\":%d,\"bars\":[", symbol, offsetHours);
      for(int i = 0; i < copied - 1; i++)
      {
         MqlRates bar = rates[i];
         if(i > 0) payload += ",";
         payload += StringFormat("{\"openMs\":%I64d,\"open\":%s,\"high\":%s,\"low\":%s,\"close\":%s,\"volume\":%I64d,\"spreadPoints\":%d}",
            ((long)bar.time - offsetHours * 3600) * 1000,
            DoubleToString(bar.open, digits), DoubleToString(bar.high, digits),
            DoubleToString(bar.low, digits), DoubleToString(bar.close, digits),
            bar.tick_volume, bar.spread);
      }
      payload += "]}";
      FileWriteString(fh, payload);
      FileClose(fh);
      if(FileMove(tmp, 0, file, FILE_REWRITE)) lastCandleExport[s] = latestClosed;
   }
}

string JsonEscape(string s)
{
   StringReplace(s, "\\", "\\\\");
   StringReplace(s, "\"", "\\\"");
   StringReplace(s, "\n", " ");
   StringReplace(s, "\r", " ");
   return s;
}

string ExtractJsonStr(string json, string key)
{
   string pat = "\"" + key + "\"";
   int p = StringFind(json, pat);
   if(p < 0) return "";
   int colon = StringFind(json, ":", p + StringLen(pat));
   if(colon < 0) return "";
   int start = StringFind(json, "\"", colon + 1);
   if(start < 0) return "";
   start++;
   int end = StringFind(json, "\"", start);
   if(end < 0) return "";
   return StringSubstr(json, start, end - start);
}

double ExtractJsonNum(string json, string key)
{
   string pat = "\"" + key + "\"";
   int p = StringFind(json, pat);
   if(p < 0) return 0.0;
   int colon = StringFind(json, ":", p + StringLen(pat));
   if(colon < 0) return 0.0;
   int start = colon + 1;
   int len = StringLen(json);
   while(start < len && StringGetCharacter(json, start) == ' ') start++;
   int end = start;
   while(end < len)
   {
      ushort ch = StringGetCharacter(json, end);
      if((ch >= '0' && ch <= '9') || ch == '.' || ch == '-' || ch == '+') end++;
      else break;
   }
   if(end <= start) return 0.0;
   return StringToDouble(StringSubstr(json, start, end - start));
}

bool HasJsonNum(string json, string key)
{
   string pat = "\"" + key + "\"";
   int p = StringFind(json, pat);
   if(p < 0) return false;
   int colon = StringFind(json, ":", p + StringLen(pat));
   if(colon < 0) return false;
   int start = colon + 1;
   int len = StringLen(json);
   while(start < len && StringGetCharacter(json, start) == ' ') start++;
   if(start >= len) return false;
   ushort ch = StringGetCharacter(json, start);
   return ((ch >= '0' && ch <= '9') || ch == '-' || ch == '+');
}

void WriteStateJson()
{
   int fh = FileOpen(stateTmp, FILE_WRITE | FILE_TXT | FILE_ANSI);
   if(fh == INVALID_HANDLE) return;

   string broker = JsonEscape(AccountInfoString(ACCOUNT_COMPANY));
   string server = JsonEscape(AccountInfoString(ACCOUNT_SERVER));
   string name   = JsonEscape(AccountInfoString(ACCOUNT_NAME));
   string curr   = JsonEscape(AccountInfoString(ACCOUNT_CURRENCY));
   long   login  = AccountInfoInteger(ACCOUNT_LOGIN);
   long   lev    = AccountInfoInteger(ACCOUNT_LEVERAGE);
   bool   allowed = (bool)AccountInfoInteger(ACCOUNT_TRADE_ALLOWED) && (bool)TerminalInfoInteger(TERMINAL_TRADE_ALLOWED);

   string accJson = StringFormat(
      "\"account\":{\"broker\":\"%s\",\"server\":\"%s\",\"name\":\"%s\",\"login\":\"%I64d\",\"currency\":\"%s\",\"balance\":%.2f,\"equity\":%.2f,\"margin\":%.2f,\"freeMargin\":%.2f,\"leverage\":%I64d,\"tradeAllowed\":%s}",
      broker, server, name, login, curr,
      AccountInfoDouble(ACCOUNT_BALANCE),
      AccountInfoDouble(ACCOUNT_EQUITY),
      AccountInfoDouble(ACCOUNT_MARGIN),
      AccountInfoDouble(ACCOUNT_MARGIN_FREE),
      lev,
      allowed ? "true" : "false"
   );

   // Positions
   string posJson = "\"positions\":[";
   int pTotal = PositionsTotal();
   for(int i = 0; i < pTotal; i++)
   {
      ulong ticket = PositionGetTicket(i);
      if(ticket == 0) continue;
      if(i > 0) posJson += ",";
      long pType = PositionGetInteger(POSITION_TYPE);
      string tStr = (pType == POSITION_TYPE_BUY) ? "POSITION_TYPE_BUY" : "POSITION_TYPE_SELL";
      datetime tOpen = (datetime)PositionGetInteger(POSITION_TIME);
      posJson += StringFormat(
         "{\"id\":\"%I64u\",\"symbol\":\"%s\",\"type\":\"%s\",\"volume\":%.4f,\"openPrice\":%.5f,\"currentPrice\":%.5f,\"stopLoss\":%.5f,\"takeProfit\":%.5f,\"profit\":%.2f,\"swap\":%.2f,\"commission\":0.0,\"time\":\"%s\",\"comment\":\"%s\"}",
         ticket,
         JsonEscape(PositionGetString(POSITION_SYMBOL)),
         tStr,
         PositionGetDouble(POSITION_VOLUME),
         PositionGetDouble(POSITION_PRICE_OPEN),
         PositionGetDouble(POSITION_PRICE_CURRENT),
         PositionGetDouble(POSITION_SL),
         PositionGetDouble(POSITION_TP),
         PositionGetDouble(POSITION_PROFIT),
         PositionGetDouble(POSITION_SWAP),
         TimeToString(tOpen, TIME_DATE | TIME_SECONDS),
         JsonEscape(PositionGetString(POSITION_COMMENT))
      );
   }
   posJson += "]";

   // Pending orders
   string ordJson = "\"orders\":[";
   int oTotal = OrdersTotal();
   for(int i = 0; i < oTotal; i++)
   {
      ulong ticket = OrderGetTicket(i);
      if(ticket == 0) continue;
      if(i > 0) ordJson += ",";
      ENUM_ORDER_TYPE ot = (ENUM_ORDER_TYPE)OrderGetInteger(ORDER_TYPE);
      string otStr = EnumToString(ot);
      datetime tSetup = (datetime)OrderGetInteger(ORDER_TIME_SETUP);
      ordJson += StringFormat(
         "{\"id\":\"%I64u\",\"symbol\":\"%s\",\"type\":\"%s\",\"volume\":%.4f,\"openPrice\":%.5f,\"stopLoss\":%.5f,\"takeProfit\":%.5f,\"time\":\"%s\",\"comment\":\"%s\"}",
         ticket,
         JsonEscape(OrderGetString(ORDER_SYMBOL)),
         otStr,
         OrderGetDouble(ORDER_VOLUME_CURRENT),
         OrderGetDouble(ORDER_PRICE_OPEN),
         OrderGetDouble(ORDER_SL),
         OrderGetDouble(ORDER_TP),
         TimeToString(tSetup, TIME_DATE | TIME_SECONDS),
         JsonEscape(OrderGetString(ORDER_COMMENT))
      );
   }
   ordJson += "]";

   // 30-day deal history
   string dealJson = "\"deals\":[";
   datetime nowT = TimeCurrent() + 3600;
   datetime fromT = TimeCurrent() - 30 * 86400;
   if(HistorySelect(fromT, nowT))
   {
      int dTotal = HistoryDealsTotal();
      int count = 0;
      for(int i = dTotal - 1; i >= 0 && count < 150; i--)
      {
         ulong dTicket = HistoryDealGetTicket(i);
         if(dTicket == 0) continue;
         long dType = HistoryDealGetInteger(dTicket, DEAL_TYPE);
         if(dType != DEAL_TYPE_BUY && dType != DEAL_TYPE_SELL) continue;
         if(count > 0) dealJson += ",";
         count++;
         string dtStr = (dType == DEAL_TYPE_BUY) ? "DEAL_TYPE_BUY" : "DEAL_TYPE_SELL";
         long eType = HistoryDealGetInteger(dTicket, DEAL_ENTRY);
         string etStr = (eType == DEAL_ENTRY_IN) ? "DEAL_ENTRY_IN" : ((eType == DEAL_ENTRY_OUT) ? "DEAL_ENTRY_OUT" : "DEAL_ENTRY_INOUT");
         datetime dt = (datetime)HistoryDealGetInteger(dTicket, DEAL_TIME);
         dealJson += StringFormat(
            "{\"id\":\"%I64u\",\"positionId\":\"%I64d\",\"symbol\":\"%s\",\"type\":\"%s\",\"entryType\":\"%s\",\"volume\":%.4f,\"price\":%.5f,\"profit\":%.2f,\"commission\":%.2f,\"swap\":%.2f,\"time\":\"%s\"}",
            dTicket,
            HistoryDealGetInteger(dTicket, DEAL_POSITION_ID),
            JsonEscape(HistoryDealGetString(dTicket, DEAL_SYMBOL)),
            dtStr, etStr,
            HistoryDealGetDouble(dTicket, DEAL_VOLUME),
            HistoryDealGetDouble(dTicket, DEAL_PRICE),
            HistoryDealGetDouble(dTicket, DEAL_PROFIT),
            HistoryDealGetDouble(dTicket, DEAL_COMMISSION),
            HistoryDealGetDouble(dTicket, DEAL_SWAP),
            TimeToString(dt, TIME_DATE | TIME_SECONDS)
         );
      }
   }
   dealJson += "]";

   // Live quotes & spreads for BTCUSD, XAUUSD, NAS100
   string qSyms[3] = {"BTCUSD", "XAUUSD", "NAS100"};
   string quotesJson = "\"quotes\":{";
   for(int qi = 0; qi < 3; qi++)
   {
      string qs = qSyms[qi];
      SymbolSelect(qs, true);
      double bid = SymbolInfoDouble(qs, SYMBOL_BID);
      double ask = SymbolInfoDouble(qs, SYMBOL_ASK);
      double sp  = (bid > 0.0 && ask >= bid) ? (ask - bid) : 0.0;
      if(qi > 0) quotesJson += ",";
      quotesJson += StringFormat("\"%s\":{\"bid\":%.5f,\"ask\":%.5f,\"spreadPts\":%.2f}", qs, bid, ask, sp);
   }
   quotesJson += "}";

   FileWriteString(fh, "{" + accJson + "," + posJson + "," + ordJson + "," + dealJson + "," + quotesJson + "}");
   FileClose(fh);
   FileMove(stateTmp, 0, stateFile, FILE_REWRITE);
}

void ProcessCommandIfPresent()
{
   if(!FileIsExist(cmdFile)) return;
   int fh = FileOpen(cmdFile, FILE_READ | FILE_TXT | FILE_ANSI);
   if(fh == INVALID_HANDLE) return;
   string json = FileReadString(fh, (int)FileSize(fh));
   FileClose(fh);
   FileDelete(cmdFile);

   string cmdId     = ExtractJsonStr(json, "cmdId");
   string action    = ExtractJsonStr(json, "actionType");
   string symbol    = ExtractJsonStr(json, "symbol");
   string comment   = ExtractJsonStr(json, "comment");
   double volume    = ExtractJsonNum(json, "volume");
   double openPrice = ExtractJsonNum(json, "openPrice");
   double sl        = ExtractJsonNum(json, "stopLoss");
   double tp        = ExtractJsonNum(json, "takeProfit");
   ulong  posId     = (ulong)StringToInteger(ExtractJsonStr(json, "positionId"));
   ulong  ordId     = (ulong)StringToInteger(ExtractJsonStr(json, "orderId"));

   bool ok = false;
   if(action == "ORDER_TYPE_BUY")
      ok = trade.Buy(volume, symbol, 0.0, sl, tp, comment);
   else if(action == "ORDER_TYPE_SELL")
      ok = trade.Sell(volume, symbol, 0.0, sl, tp, comment);
   else if(action == "ORDER_TYPE_BUY_LIMIT")
      ok = trade.BuyLimit(volume, openPrice, symbol, sl, tp, ORDER_TIME_GTC, 0, comment);
   else if(action == "ORDER_TYPE_SELL_LIMIT")
      ok = trade.SellLimit(volume, openPrice, symbol, sl, tp, ORDER_TIME_GTC, 0, comment);
   else if(action == "ORDER_TYPE_BUY_STOP")
      ok = trade.BuyStop(volume, openPrice, symbol, sl, tp, ORDER_TIME_GTC, 0, comment);
   else if(action == "ORDER_TYPE_SELL_STOP")
      ok = trade.SellStop(volume, openPrice, symbol, sl, tp, ORDER_TIME_GTC, 0, comment);
   else if(action == "POSITION_CLOSE_ID" && posId > 0)
   {
      if(HasJsonNum(json, "volume") && volume > 0 && PositionSelectByTicket(posId) && volume < PositionGetDouble(POSITION_VOLUME) - 1e-6)
         ok = trade.PositionClosePartial(posId, volume);
      else
         ok = trade.PositionClose(posId);
   }
   else if(action == "ORDER_CANCEL" && ordId > 0)
      ok = trade.OrderDelete(ordId);
   else if(action == "ORDER_MODIFY" && ordId > 0)
   {
      if(OrderSelect(ordId))
      {
         double modSl = HasJsonNum(json, "stopLoss") ? sl : OrderGetDouble(ORDER_SL);
         double modTp = HasJsonNum(json, "takeProfit") ? tp : OrderGetDouble(ORDER_TP);
         ok = trade.OrderModify(ordId, openPrice, modSl, modTp, ORDER_TIME_GTC, 0);
      }
      else
         ok = trade.OrderModify(ordId, openPrice, sl, tp, ORDER_TIME_GTC, 0);
   }
   else if(action == "POSITION_MODIFY" && posId > 0)
   {
      if(PositionSelectByTicket(posId))
      {
         double modSl = HasJsonNum(json, "stopLoss") ? sl : PositionGetDouble(POSITION_SL);
         double modTp = HasJsonNum(json, "takeProfit") ? tp : PositionGetDouble(POSITION_TP);
         ok = trade.PositionModify(posId, modSl, modTp);
      }
      else
         ok = trade.PositionModify(posId, sl, tp);
   }

   int rf = FileOpen(resFile, FILE_WRITE | FILE_TXT | FILE_ANSI);
   if(rf != INVALID_HANDLE)
   {
      string msg = ok ? "OK" : (trade.ResultRetcodeDescription() + " (" + IntegerToString((int)trade.ResultRetcode()) + ")");
      FileWriteString(rf, StringFormat("{\"cmdId\":\"%s\",\"ok\":%s,\"message\":\"%s\"}", cmdId, ok ? "true" : "false", JsonEscape(msg)));
      FileClose(rf);
   }
   WriteStateJson();
}

int OnInit()
{
   EventSetMillisecondTimer(InpTimerMs);
   WriteStateJson();
   WriteFundingPipsM1Snapshots();
   return(INIT_SUCCEEDED);
}

void OnDeinit(const int reason)
{
   EventKillTimer();
}

void OnTimer()
{
   ProcessCommandIfPresent();
   WriteStateJson();
   WriteFundingPipsM1Snapshots();
}

void OnTick()
{
   WriteStateJson();
}
//+------------------------------------------------------------------+
