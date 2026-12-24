//+------------------------------------------------------------------+
//|                                              BtcLabMt5Bridge.mq5 |
//|     Exports live MT5 state to JSON & executes local bridge cmds  |
//+------------------------------------------------------------------+
#property copyright "BTC Lab"
#property version   "1.10"
#property strict

#include <Trade\Trade.mqh>

input int InpTimerMs = 500; // Poll interval (ms)
input bool InpFiveEmaEaEnabled = true; // 0ms EA-side NAS Master 5 EMA 15/60m 4.0R LOCK+1.5@2.0
input string InpEaSymbol = "NDX100"; // Trading symbol
input double InpEaRiskUsd = 100.0; // Fixed risk per trade ($) — 100K #1 Master default
input double InpEaMinLotRiskBufferUsd = 5.0; // Allow broker minimum lot up to risk + buffer
input int InpEaEmaLen = 5; // EMA length
input int InpEaShortTfMin = 15; // Short timeframe (minutes)
input int InpEaBuyTfMin = 60; // Buy timeframe (minutes)
input double InpEaRewardRisk = 4.0; // Target R:R
input int InpEaExpiryBars = 2; // Pending order expiry (bars)
input int InpEaDailyMax = 1; // Max entries per IST day
input int InpEaDailyMaxLosses = 1; // Max SL losses per IST day
input double InpEaSpreadPts = 1.5; // Assumed spread in symbol price units
input double InpEaSlCushionR = 0.0; // SL cushion (+R)
input double InpEaTpTrimR = 0.0; // TP trim (-R)
input double InpEaMinAtrMult = 0.0; // Min candle risk (x ATR14, 0 = off)
input double InpEaMaxAtrMult = 0.0; // Max candle risk (x ATR14, 0 = off)
input double InpEaMinBodyPct = 0.0; // Min body % of candle range (0 = off)
input bool InpEaWeekdaysOnly = true; // Skip Sat/Sun (IST)
input bool InpEaAllHours = false; // Trade all 24h (false = use IST hour window)
input int InpEaSessionStartHourIst = 14; // Session start hour IST (inclusive)
input int InpEaSessionEndHourIst = 22; // Session end hour IST (exclusive, cancels pending)
input string InpEaAllowedDays = "3,4,5"; // Allowed IST weekdays (0=Sun..6=Sat, e.g. 3,4,5 = Wed-Fri)
input double InpEaBeTriggerR = 0.0; // 0R BE trigger (0 = off, straight to Profit-Lock)
input double InpEaProfitLockTrigR = 2.0; // Profit-Lock trigger (R)
input double InpEaProfitLockR = 1.50; // Profit-Lock SL offset (+R)
input ulong InpEaMagic = 51560; // EA Magic Number (NAS Master 15/60m 4.0R LOCK+1.5@2.0)

// Parallel Runner 2: NDX100 60m Structural-SL Liquidity Sweep (HTF 60m EMA50)
input bool InpLiqSweepEaEnabled = true; // Parallel 60m Structural-SL Liquidity Sweep runner
input string InpLiqSymbol = "NDX100"; // Liq Sweep symbol
input double InpLiqRiskUsd = 100.0; // Liq Sweep risk per trade ($) — 100K #1 Master default
input int InpLiqHtfEmaLen = 50; // Liq Sweep HTF 60m EMA length
input bool InpLiqStrictInside = false; // Strict inside close (false = >=/<=)
input double InpLiqRewardRisk = 5.0; // Liq Sweep target R:R
input int InpLiqExpiryBars = 1; // Liq Sweep pending order expiry (60m bars)
input int InpLiqDailyMax = 2; // Liq Sweep max entries per IST day
input bool InpLiqStopAfterWin = true; // Liq Sweep stop day after 1 win
input double InpLiqSpreadPts = 1.5; // Liq Sweep assumed spread (price units)
input double InpLiqProfitLockTrigR = 2.0; // Liq Sweep Profit-Lock trigger (R)
input double InpLiqProfitLockR = 1.50; // Liq Sweep Profit-Lock SL offset (+R)
input ulong InpLiqMagic = 60501; // Liq Sweep Magic Number (distinct from 5 EMA)

// Parallel Runner 3: NDX100 15m NY Open ORB Breakout (H1 EMA20, OPP SL, 3.0R, Lock +1.5R@2.0R)
input bool InpOrbEaEnabled = true; // Parallel 15m NY Open ORB runner
input string InpOrbSymbol = "NDX100"; // NY ORB symbol
input double InpOrbRiskUsd = 100.0; // NY ORB risk per trade ($) — 100K #1 Master default
input int InpOrbRangeMin = 15; // Opening Range duration (minutes from 09:30 NY)
input int InpOrbSigTfMin = 15; // Signal timeframe (minutes)
input int InpOrbHtfEmaLen = 20; // HTF H1 EMA length
input double InpOrbRewardRisk = 3.0; // NY ORB target R:R
input int InpOrbExpiryBars = 1; // Pending order expiry (bars)
input int InpOrbDailyMax = 2; // Max entries per NY day
input bool InpOrbStopAfterWin = true; // Stop NY day after 1 win
input double InpOrbSpreadPts = 1.5; // Assumed spread (price units)
input double InpOrbProfitLockTrigR = 2.0; // Profit-Lock trigger (R)
input double InpOrbProfitLockR = 1.50; // Profit-Lock SL offset (+R)
input ulong InpOrbMagic = 60502; // NY ORB Magic Number (distinct from 51560 & 60501)

input int InpHistoryDays = 1825; // MT5 deal history exported to the desktop panel (5 years)
input int InpHistoryMaxDeals = 5000; // Safety cap for the exported deal list

int eaShortHandle = INVALID_HANDLE;
int eaBuyHandle = INVALID_HANDLE;
int eaShortAtrHandle = INVALID_HANDLE;
int eaBuyAtrHandle = INVALID_HANDLE;
int liqHtfEmaHandle = INVALID_HANDLE;
int orbHtfEmaHandle = INVALID_HANDLE;
datetime eaLastShortBar = 0;
datetime eaLastBuyBar = 0;
datetime eaShortExpTime = 0;
datetime eaBuyExpTime = 0;
datetime liqLastBar = 0;
datetime liqExpTime = 0;
datetime orbLastBar = 0;
datetime orbExpTime = 0;
string   eaHudJson = "{}";
string   liqStatusText = "WAIT";
string   orbStatusText = "WAIT";
double   ema5LiveRiskHud = 7.5;
string   liqStateHud = "WAIT";
string   liqWaitHud = "H1 Sweep+EMA50";
double   liqRiskHud = 7.5;
int      liqEntriesHud = 0, liqWinsHud = 0, liqLossesHud = 0, liqOpenHud = 0;
double   liqRealizedHud = 0.0, liqFloatHud = 0.0;
string   orbStateHud = "WAIT_NY";
string   orbWaitHud = "NY 09:30 Open";
double   orbRiskHud = 7.5;
int      orbEntriesHud = 0, orbWinsHud = 0, orbLossesHud = 0, orbOpenHud = 0;
double   orbRealizedHud = 0.0, orbFloatHud = 0.0;
datetime eaLastHudDraw = 0;

CTrade trade;
CTrade eaTrade;
CTrade liqTrade;
CTrade orbTrade;
string stateFile = "btc_lab_mt5_state.json";
string stateTmp  = "btc_lab_mt5_state.tmp";
string cmdFile   = "btc_lab_mt5_cmd.json";
string resFile   = "btc_lab_mt5_cmd_result.json";
datetime lastCandleCheck = 0;
datetime lastCandleExport[5];
datetime lastHistoryBackfill = 0;

// Exports FundingPips M1 bars since 2026.12.01 to CSV so the local bridge never loses prior days when rolling past 1500 bars.
void WriteFundingPipsM1HistoryBackfill(bool forceNow = false)
{
   if(!forceNow && lastHistoryBackfill > 0 && (TimeLocal() - lastHistoryBackfill) < 14400) return;
   if(AccountInfoString(ACCOUNT_SERVER) != "FundingPips-SIM1") return;
   int offsetHours = (int)MathRound((double)(TimeCurrent() - TimeGMT()) / 3600.0);
   if(offsetHours != 2 && offsetHours != 3) return;
   datetime fromTime = D'2026.12.01 00:00:00';
   string names[5] = {"BTCUSD", "XAUUSD", "XAGUSD", "NDX100", "SPX500"};
   bool anyOk = false;
   for(int s = 0; s < 5; s++)
   {
      string symbol = names[s];
      if(!SymbolSelect(symbol, true)) continue;
      MqlRates latest[];
      if(CopyRates(symbol, PERIOD_M1, 0, 1, latest) != 1) continue;
      datetime through = latest[0].time - 60;
      if(through <= fromTime) continue;
      MqlRates rates[];
      ResetLastError();
      int copied = CopyRates(symbol, PERIOD_M1, fromTime, through, rates);
      if(copied <= 0) continue;
      int digits = (int)SymbolInfoInteger(symbol, SYMBOL_DIGITS);
      string file = "btc_lab_mt5_history_" + symbol + ".csv";
      string tmp = file + ".tmp";
      int fh = FileOpen(tmp, FILE_WRITE | FILE_TXT | FILE_ANSI);
      if(fh == INVALID_HANDLE) continue;
      FileWriteString(fh, StringFormat("server=%s,symbol=%s,offsetHours=%d\n", "FundingPips-SIM1", symbol, offsetHours));
      for(int i = 0; i < copied; i++)
      {
         MqlRates bar = rates[i];
         long openMs = ((long)bar.time - offsetHours * 3600) * 1000;
         FileWriteString(fh, StringFormat("%I64d,%s,%s,%s,%s,%I64d,%d\n",
            openMs,
            DoubleToString(bar.open, digits),
            DoubleToString(bar.high, digits),
            DoubleToString(bar.low, digits),
            DoubleToString(bar.close, digits),
            bar.tick_volume,
            bar.spread));
      }
      FileClose(fh);
      if(FileMove(tmp, 0, file, FILE_REWRITE)) anyOk = true;
   }
   if(anyOk) lastHistoryBackfill = TimeLocal();
}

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

void ReadEaPauseFlags(
   string todayIstStr,
   bool &outManualPause,
   bool &outStoppedToday,
   bool &outEma5Enabled,
   double &outEma5RiskUsd,
   bool &outLiqEnabled,
   double &outLiqRiskUsd,
   bool &outOrbEnabled,
   double &outOrbRiskUsd
)
{
   outManualPause = false;
   outStoppedToday = false;
   outEma5Enabled = InpFiveEmaEaEnabled;
   outEma5RiskUsd = InpEaRiskUsd;
   outLiqEnabled = InpLiqSweepEaEnabled;
   outLiqRiskUsd = InpLiqRiskUsd;
   outOrbEnabled = InpOrbEaEnabled;
   outOrbRiskUsd = InpOrbRiskUsd;
   string ctrlFile = "btc_lab_ea_control.json";
   if(!FileIsExist(ctrlFile)) return;
   int fh = FileOpen(ctrlFile, FILE_READ | FILE_TXT | FILE_ANSI);
   if(fh == INVALID_HANDLE) return;
   string raw = "";
   while(!FileIsEnding(fh))
   {
      if(raw != "") raw += "\n";
      raw += FileReadString(fh);
   }
   FileClose(fh);
   string lower = raw;
   StringToLower(lower);
   if(StringFind(lower, "\"paused\":true") >= 0 || StringFind(lower, "\"paused\": true") >= 0)
      outManualPause = true;
   string pDate = ExtractJsonStr(lower, "pausedate");
   if(pDate != "" && todayIstStr != "" && pDate == todayIstStr)
      outStoppedToday = true;
   if(StringFind(lower, "\"ema5enabled\":false") >= 0 || StringFind(lower, "\"ema5enabled\": false") >= 0)
      outEma5Enabled = false;
   else if(StringFind(lower, "\"ema5enabled\":true") >= 0 || StringFind(lower, "\"ema5enabled\": true") >= 0)
      outEma5Enabled = true;
   if(StringFind(lower, "\"liqenabled\":false") >= 0 || StringFind(lower, "\"liqenabled\": false") >= 0)
      outLiqEnabled = false;
   else if(StringFind(lower, "\"liqenabled\":true") >= 0 || StringFind(lower, "\"liqenabled\": true") >= 0)
      outLiqEnabled = true;
   if(HasJsonNum(lower, "ema5riskusd"))
   {
      double r = ExtractJsonNum(lower, "ema5riskusd");
      if(r >= 1.0 && r <= 10000.0) outEma5RiskUsd = r;
   }
   if(HasJsonNum(lower, "liqriskusd"))
   {
      double r = ExtractJsonNum(lower, "liqriskusd");
      if(r >= 1.0 && r <= 10000.0) outLiqRiskUsd = r;
   }
   if(StringFind(lower, "\"orbenabled\":false") >= 0 || StringFind(lower, "\"orbenabled\": false") >= 0)
      outOrbEnabled = false;
   else if(StringFind(lower, "\"orbenabled\":true") >= 0 || StringFind(lower, "\"orbenabled\": true") >= 0)
      outOrbEnabled = true;
   if(HasJsonNum(lower, "orbriskusd"))
   {
      double r = ExtractJsonNum(lower, "orbriskusd");
      if(r >= 1.0 && r <= 10000.0) outOrbRiskUsd = r;
   }
}

bool IsOrbTag(ulong magic, string cmt)
{
   return (magic == InpOrbMagic || StringFind(cmt, "ORB15-EA") >= 0);
}

bool IsLiqTag(ulong magic, string cmt)
{
   return (magic == InpLiqMagic || StringFind(cmt, "LIQ60-EA") >= 0);
}

double EaLotsForRiskCustom(ENUM_ORDER_TYPE orderType, string sym, double entry, double sl, double riskUsd)
{
   double minLot = SymbolInfoDouble(sym, SYMBOL_VOLUME_MIN);
   double maxLot = SymbolInfoDouble(sym, SYMBOL_VOLUME_MAX);
   double lotStep = SymbolInfoDouble(sym, SYMBOL_VOLUME_STEP);
   if(minLot <= 0.0 || maxLot <= 0.0 || lotStep <= 0.0 || entry <= 0.0 || sl <= 0.0 || riskUsd <= 0.0) return 0.0;
   double oneLotPnl = 0.0;
   if(!OrderCalcProfit(orderType, sym, 1.0, entry, sl, oneLotPnl)) return 0.0;
   double lossPerLot = MathAbs(oneLotPnl);
   if(lossPerLot <= 0.0) return 0.0;
   double rawLots = riskUsd / lossPerLot;
   if(rawLots < minLot && lossPerLot * minLot > riskUsd + MathMax(0.0, InpEaMinLotRiskBufferUsd)) return 0.0;
   double lots = MathFloor(rawLots / lotStep + 1e-9) * lotStep;
   if(rawLots < minLot) lots = minLot;
   lots = MathMin(maxLot, lots);
   if(lots < minLot) return 0.0;
   return NormalizeDouble(lots, 8);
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

   // Historical deal feed for the desktop panel. Keep this read-only export broad
   // enough to cover the requested five-year review while bounding the JSON size.
   string dealJson = "\"deals\":[";
   datetime nowT = TimeCurrent() + 3600;
   int historyDays = MathMax(1, InpHistoryDays);
   int historyMax = MathMax(100, InpHistoryMaxDeals);
   datetime fromT = TimeCurrent() - historyDays * 86400;
   if(HistorySelect(fromT, nowT))
   {
      int dTotal = HistoryDealsTotal();
      int count = 0;
      for(int i = dTotal - 1; i >= 0 && count < historyMax; i--)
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

   FileWriteString(fh, "{" + accJson + "," + posJson + "," + ordJson + "," + dealJson + "," + quotesJson + ",\"eaHud\":" + eaHudJson + "}");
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
   else if(action == "EXPORT_M1_HISTORY")
   {
      WriteFundingPipsM1HistoryBackfill(true);
      ok = true;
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

ENUM_TIMEFRAMES EaTfFromMinutes(int m)
{
   switch(m)
   {
      case 1:  return PERIOD_M1;
      case 3:  return PERIOD_M3;
      case 5:  return PERIOD_M5;
      case 10: return PERIOD_M10;
      case 15: return PERIOD_M15;
      case 30: return PERIOD_M30;
      case 60: return PERIOD_H1;
      default: return PERIOD_M5;
   }
}

bool IsEaTag(ulong magic, string cmt)
{
   return (magic == InpEaMagic || StringFind(cmt, "EMA5-EA") >= 0);
}

// Size from the broker's actual contract/tick-value model. The broker minimum
// lot may exceed base risk only inside the explicit small buffer.
double EaLotsForRisk(ENUM_ORDER_TYPE orderType, string sym, double entry, double sl)
{
   return EaLotsForRiskCustom(orderType, sym, entry, sl, InpEaRiskUsd);
}

void CountTodayEaStats(
   string sym, datetime gmtNow,
   int &entriesOut, int &lossesOut,
   int &winsOut, int &beOut, int &openOut, double &realizedNetOut
)
{
   entriesOut = 0;
   lossesOut = 0;
   winsOut = 0;
   beOut = 0;
   openOut = 0;
   realizedNetOut = 0.0;
   datetime istDayStartGmt = ((gmtNow + 19800) / 86400) * 86400 - 19800;
   int offsetSec = (int)(TimeCurrent() - TimeGMT());
   datetime dayStartServer = istDayStartGmt + offsetSec;

   ulong posIds[];
   double posGross[];
   double posNet[];
   bool posHasOut[];
   int posCount = 0;

   if(HistorySelect(dayStartServer, TimeCurrent() + 3600))
   {
      int dTotal = HistoryDealsTotal();
      for(int i = 0; i < dTotal; i++)
      {
         ulong dTicket = HistoryDealGetTicket(i);
         if(dTicket == 0) continue;
         if(HistoryDealGetString(dTicket, DEAL_SYMBOL) != sym) continue;
         long entryType = HistoryDealGetInteger(dTicket, DEAL_ENTRY);
         ulong magic = (ulong)HistoryDealGetInteger(dTicket, DEAL_MAGIC);
         string cmt = HistoryDealGetString(dTicket, DEAL_COMMENT);
         ulong pid = (ulong)HistoryDealGetInteger(dTicket, DEAL_POSITION_ID);
         if(pid == 0) continue;

         int idx = -1;
         for(int k = 0; k < posCount; k++)
         {
            if(posIds[k] == pid) { idx = k; break; }
         }
         double dProfit = HistoryDealGetDouble(dTicket, DEAL_PROFIT);
         double dCost   = HistoryDealGetDouble(dTicket, DEAL_COMMISSION) + HistoryDealGetDouble(dTicket, DEAL_SWAP);
         if(entryType == DEAL_ENTRY_IN && IsEaTag(magic, cmt))
         {
            if(idx < 0)
            {
               ArrayResize(posIds, posCount + 1);
               ArrayResize(posGross, posCount + 1);
               ArrayResize(posNet, posCount + 1);
               ArrayResize(posHasOut, posCount + 1);
               posIds[posCount] = pid;
               posGross[posCount] = dProfit;
               posNet[posCount] = dCost;
               posHasOut[posCount] = false;
               posCount++;
            }
         }
         else if(entryType == DEAL_ENTRY_OUT && (idx >= 0 || magic == InpEaMagic))
         {
            if(idx < 0)
            {
               ArrayResize(posIds, posCount + 1);
               ArrayResize(posGross, posCount + 1);
               ArrayResize(posNet, posCount + 1);
               ArrayResize(posHasOut, posCount + 1);
               posIds[posCount] = pid;
               posGross[posCount] = 0.0;
               posNet[posCount] = 0.0;
               posHasOut[posCount] = false;
               idx = posCount++;
            }
            posGross[idx] += dProfit;
            posNet[idx] += dProfit + dCost;
            posHasOut[idx] = true;
         }
      }
   }
   entriesOut = posCount;
   for(int k = 0; k < posCount; k++)
   {
      realizedNetOut += posNet[k];
      if(!posHasOut[k]) { openOut++; continue; }
      if(MathAbs(posGross[k]) <= 0.50) beOut++;
      else if(posNet[k] > 0.0) winsOut++;
      else lossesOut++;
   }
   for(int i = 0; i < PositionsTotal(); i++)
   {
      ulong pt = PositionGetTicket(i);
      if(pt == 0 || PositionGetString(POSITION_SYMBOL) != sym) continue;
      if(!IsEaTag((ulong)PositionGetInteger(POSITION_MAGIC), PositionGetString(POSITION_COMMENT))) continue;
      datetime pOpen = (datetime)PositionGetInteger(POSITION_TIME);
      if(pOpen < dayStartServer) continue;
      ulong pid = (ulong)PositionGetInteger(POSITION_IDENTIFIER);
      bool seen = false;
      for(int k = 0; k < posCount; k++) { if(posIds[k] == pid) { seen = true; break; } }
      if(!seen) { entriesOut++; openOut++; }
   }
}

void DrawHudLine(string name, int xDist, int yDist, string text, color clr, int fontSize = 8)
{
   if(ObjectFind(0, name) < 0)
   {
      ObjectCreate(0, name, OBJ_LABEL, 0, 0, 0);
      ObjectSetInteger(0, name, OBJPROP_CORNER, CORNER_RIGHT_UPPER);
      ObjectSetInteger(0, name, OBJPROP_ANCHOR, ANCHOR_LEFT_UPPER);
      ObjectSetInteger(0, name, OBJPROP_SELECTABLE, false);
      ObjectSetInteger(0, name, OBJPROP_HIDDEN, true);
      ObjectSetString(0, name, OBJPROP_FONT, "Consolas");
   }
   ObjectSetInteger(0, name, OBJPROP_XDISTANCE, xDist);
   ObjectSetInteger(0, name, OBJPROP_YDISTANCE, yDist);
   ObjectSetInteger(0, name, OBJPROP_FONTSIZE, fontSize);
   ObjectSetInteger(0, name, OBJPROP_COLOR, clr);
   ObjectSetString(0, name, OBJPROP_TEXT, text);
}

void DeleteChartHud()
{
   for(int i = ObjectsTotal(0) - 1; i >= 0; i--)
   {
      string oname = ObjectName(0, i);
      if(StringFind(oname, "BtcHud_") == 0) ObjectDelete(0, oname);
   }
}

void UpdateChartHud(
   string windowState, int entriesToday, int winsToday, int lossesToday, int beToday, int openToday,
   double realizedNetToday, double floatPnlToday, double spreadPts,
   bool sNoTouch, double sEmaVal, double sGapPts, double sRangePts, double sAtrMult, bool sAtrOk, double sBodyPct, bool sBodyOk, string sStatus,
   bool sLiveNoTouch, double sLiveBodyPct, int sSecsLeft,
   bool bNoTouch, double bEmaVal, double bGapPts, double bRangePts, double bAtrMult, bool bAtrOk, double bBodyPct, bool bBodyOk, string bStatus,
   bool bLiveNoTouch, double bLiveBodyPct, int bSecsLeft,
   string orderSummary, string posSummary, double posFloatR
)
{
   string bgName = "BtcHud_Bg";
   if(ObjectFind(0, bgName) < 0)
   {
      ObjectCreate(0, bgName, OBJ_RECTANGLE_LABEL, 0, 0, 0);
      ObjectSetInteger(0, bgName, OBJPROP_CORNER, CORNER_RIGHT_UPPER);
      ObjectSetInteger(0, bgName, OBJPROP_BGCOLOR, C'17,17,27');
      ObjectSetInteger(0, bgName, OBJPROP_BORDER_COLOR, C'69,71,90');
      ObjectSetInteger(0, bgName, OBJPROP_BORDER_TYPE, BORDER_FLAT);
      ObjectSetInteger(0, bgName, OBJPROP_SELECTABLE, false);
      ObjectSetInteger(0, bgName, OBJPROP_HIDDEN, true);
   }
   int panelW = 540;
   ObjectSetInteger(0, bgName, OBJPROP_XDISTANCE, panelW + 4);
   ObjectSetInteger(0, bgName, OBJPROP_YDISTANCE, 6);
   ObjectSetInteger(0, bgName, OBJPROP_XSIZE, panelW);
   ObjectSetInteger(0, bgName, OBJPROP_YSIZE, 178);

   // Clear old unused row labels if resizing from previous HUD layout
   string oldNames[] = {"BtcHud_L8", "BtcHud_L9", "BtcHud_R0", "BtcHud_R1", "BtcHud_R2", "BtcHud_R3", "BtcHud_R4", "BtcHud_R5", "BtcHud_R6", "BtcHud_R7"};
   for(int k = 0; k < ArraySize(oldNames); k++)
      if(ObjectFind(0, oldNames[k]) >= 0) ObjectDelete(0, oldNames[k]);

   // Columns (distances from RIGHT edge for CORNER_RIGHT_UPPER)
   int xColPreset = panelW - 4;
   int xColState  = panelW - 60;
   int xColTrd    = panelW - 134;
   int xColPnl    = panelW - 180;
   int xColRisk   = panelW - 252;
   int xColWait   = panelW - 302;
   int xRightHalf = 225;

   color cHead  = C'137,220,235';
   color cText  = C'205,214,244';
   color cPass  = C'166,227,161';
   color cWarn  = C'249,226,175';
   color cFail  = C'243,139,168';
   color cMuted = C'147,153,178';

   string sTimer = StringFormat("%02d:%02d", sSecsLeft / 60, sSecsLeft % 60);
   string bTimer = StringFormat("%02d:%02d", bSecsLeft / 60, bSecsLeft % 60);

   // Combined 3-strategy today totals
   int totEntries  = entriesToday + liqEntriesHud + orbEntriesHud;
   int totWins     = winsToday + liqWinsHud + orbWinsHud;
   int totLosses   = lossesToday + liqLossesHud + orbLossesHud;
   int totOpen     = openToday + liqOpenHud + orbOpenHud;
   double totReal  = realizedNetToday + liqRealizedHud + orbRealizedHud;
   double totFloat = floatPnlToday + liqFloatHud + orbFloatHud;
   double totNet   = totReal + totFloat;
   int totDecided  = totWins + totLosses;
   string wrStr    = (totDecided > 0) ? StringFormat("%.0f%%", totWins * 100.0 / totDecided) : "--";

   double ema5Net  = realizedNetToday + floatPnlToday;
   double liqNet   = liqRealizedHud + liqFloatHud;
   double orbNet   = orbRealizedHud + orbFloatHud;

   string ema5State = (windowState == "ACTIVE") ? "ACTIVE" : ((windowState == "OUT_SESSION") ? "OUT_WIN" : windowState);
   string ema5Wait  = "";
   if(posSummary != "NONE") ema5Wait = StringFormat("%s (%+.2fR)", posSummary, posFloatR);
   else if(orderSummary != "NONE") ema5Wait = orderSummary;
   else if(windowState == "ACTIVE") ema5Wait = StringFormat("%dm %s (%s) | %dm %s (%s)", InpEaShortTfMin, sTimer, sStatus, InpEaBuyTfMin, bTimer, bStatus);
   else if(windowState == "OUT_SESSION") ema5Wait = StringFormat("Wed-Fri %02d:00-%02d:00 IST", InpEaSessionStartHourIst, InpEaSessionEndHourIst);
   else ema5Wait = windowState;

   double bal = AccountInfoDouble(ACCOUNT_BALANCE);
   double eq  = AccountInfoDouble(ACCOUNT_EQUITY);
   int activeCnt = ((ema5State != "OFF" && ema5State != "PAUSED" && ema5State != "STOP_DAY") ? 1 : 0)
                 + ((liqStateHud != "OFF" && liqStateHud != "PAUSED" && liqStateHud != "STOP_DAY") ? 1 : 0)
                 + ((orbStateHud != "OFF" && orbStateHud != "PAUSED" && orbStateHud != "STOP_DAY") ? 1 : 0);
   double maxSimRisk = ema5LiveRiskHud + liqRiskHud + orbRiskHud;
   double curOpenRisk = (openToday > 0 ? ema5LiveRiskHud : 0.0) + (liqOpenHud > 0 ? liqRiskHud : 0.0) + (orbOpenHud > 0 ? orbRiskHud : 0.0);

   color cEma5St = (ema5State == "ACTIVE") ? cPass : ((ema5State == "OUT_WIN" || ema5State == "WEEKEND") ? cWarn : cFail);
   color cLiqSt  = (liqStateHud == "ACTIVE") ? cPass : ((liqStateHud == "WKND" || liqStateHud == "CAP") ? cWarn : cFail);
   color cOrbSt  = (orbStateHud == "ACTIVE") ? cPass : ((orbStateHud == "WAIT_NY" || orbStateHud == "WKND" || orbStateHud == "CAP") ? cWarn : cFail);

   // Row 0: Header
   DrawHudLine("BtcHud_L0", xColPreset, 10, StringFormat("%s  3-STRAT LIVE  |  %d/3 ON", InpEaSymbol, activeCnt), cHead, 8);
   DrawHudLine("BtcHud_H1", xRightHalf, 10, StringFormat("Sprd %.1f | Bal $%.2f | Eq $%.2f", spreadPts, bal, eq), cText, 8);

   // Row 1: Combined Today (IST) Total Trades + P&L
   DrawHudLine("BtcHud_L1", xColPreset, 28,
      StringFormat("TODAY: %d Trd  (%dW/%dL/%dBE | %d Open)  WR %s", totEntries, totWins, totLosses, beToday, totOpen, wrStr),
      cText, 8);
   DrawHudLine("BtcHud_T1", xRightHalf, 28,
      StringFormat("P&L %s$%.2f  (R %s$%.2f | F %s$%.2f)",
         totNet >= 0 ? "+" : "-", MathAbs(totNet),
         totReal >= 0 ? "+" : "-", MathAbs(totReal),
         totFloat >= 0 ? "+" : "-", MathAbs(totFloat)),
      totNet >= 0 ? cPass : cFail, 8);

   // Row 2: Table column headers
   DrawHudLine("BtcHud_C0", xColPreset, 48, "PRESET", cMuted, 7);
   DrawHudLine("BtcHud_C1", xColState,  48, "STATUS", cMuted, 7);
   DrawHudLine("BtcHud_C2", xColTrd,    48, "TRD", cMuted, 7);
   DrawHudLine("BtcHud_C3", xColPnl,    48, "P&L TODAY", cMuted, 7);
   DrawHudLine("BtcHud_C4", xColRisk,   48, "RISK", cMuted, 7);
   DrawHudLine("BtcHud_C5", xColWait,   48, "WAITING FOR / LIVE", cMuted, 7);

   // Row 3: EMA5
   DrawHudLine("BtcHud_E0", xColPreset, 66, "EMA5", cText, 7);
   DrawHudLine("BtcHud_E1", xColState,  66, ema5State, cEma5St, 7);
   DrawHudLine("BtcHud_E2", xColTrd,    66, StringFormat("%d/%d", entriesToday, InpEaDailyMax), cText, 7);
   DrawHudLine("BtcHud_E3", xColPnl,    66, StringFormat("%s$%.2f", ema5Net >= 0 ? "+" : "-", MathAbs(ema5Net)), ema5Net > 0 ? cPass : (ema5Net < 0 ? cFail : cMuted), 7);
   DrawHudLine("BtcHud_E4", xColRisk,   66, StringFormat("$%.1f", ema5LiveRiskHud), cText, 7);
   DrawHudLine("BtcHud_E5", xColWait,   66, ema5Wait, (posSummary != "NONE" || orderSummary != "NONE") ? cWarn : cMuted, 7);

   // Row 4: LIQ60
   DrawHudLine("BtcHud_Q0", xColPreset, 84, "LIQ60", cText, 7);
   DrawHudLine("BtcHud_Q1", xColState,  84, liqStateHud, cLiqSt, 7);
   DrawHudLine("BtcHud_Q2", xColTrd,    84, StringFormat("%d/%d", liqEntriesHud, InpLiqDailyMax), cText, 7);
   DrawHudLine("BtcHud_Q3", xColPnl,    84, StringFormat("%s$%.2f", liqNet >= 0 ? "+" : "-", MathAbs(liqNet)), liqNet > 0 ? cPass : (liqNet < 0 ? cFail : cMuted), 7);
   DrawHudLine("BtcHud_Q4", xColRisk,   84, StringFormat("$%.1f", liqRiskHud), cText, 7);
   DrawHudLine("BtcHud_Q5", xColWait,   84, liqWaitHud, (StringFind(liqWaitHud, "OPEN") == 0 || StringFind(liqWaitHud, "ARMED") == 0) ? cWarn : cMuted, 7);

   // Row 5: ORB15
   DrawHudLine("BtcHud_O0", xColPreset, 102, "ORB15", cText, 7);
   DrawHudLine("BtcHud_O1", xColState,  102, orbStateHud, cOrbSt, 7);
   DrawHudLine("BtcHud_O2", xColTrd,    102, StringFormat("%d/%d", orbEntriesHud, InpOrbDailyMax), cText, 7);
   DrawHudLine("BtcHud_O3", xColPnl,    102, StringFormat("%s$%.2f", orbNet >= 0 ? "+" : "-", MathAbs(orbNet)), orbNet > 0 ? cPass : (orbNet < 0 ? cFail : cMuted), 7);
   DrawHudLine("BtcHud_O4", xColRisk,   102, StringFormat("$%.1f", orbRiskHud), cText, 7);
   DrawHudLine("BtcHud_O5", xColWait,   102, orbWaitHud, (StringFind(orbWaitHud, "OPEN") == 0 || StringFind(orbWaitHud, "ARMED") == 0) ? cWarn : cMuted, 7);

   // Row 6: EMA5 signal insights (compact)
   DrawHudLine("BtcHud_L2", xColPreset, 124,
      StringFormat("EMA%d: %.1f/%0.1f  |  Gap %+.0f(%s)/%+.0f(%s)  |  ATR %.2fx(%s)/%.2fx(%s)",
         InpEaEmaLen, sEmaVal, bEmaVal,
         sGapPts, sNoTouch ? "OK" : "WT", bGapPts, bNoTouch ? "OK" : "WT",
         sAtrMult, sAtrOk ? "OK" : "NO", bAtrMult, bAtrOk ? "OK" : "NO"),
      cMuted, 7);

   // Row 7: Body / live timers
   DrawHudLine("BtcHud_L3", xColPreset, 141,
      StringFormat("Body: %.0f%%(%s)/%.0f%%(%s)  |  Live: %s%.0f%% (%s) / %s%.0f%% (%s)  |  Rng %.0f/%.0fp",
         sBodyPct * 100.0, sBodyOk ? "OK" : "NO", bBodyPct * 100.0, bBodyOk ? "OK" : "NO",
         sLiveNoTouch ? "OK " : "WT ", sLiveBodyPct * 100.0, sTimer,
         bLiveNoTouch ? "OK " : "WT ", bLiveBodyPct * 100.0, bTimer,
         sRangePts, bRangePts),
      cMuted, 7);

   // Row 8: Risk & Profit-Lock footer
   DrawHudLine("BtcHud_L4", xColPreset, 158,
      StringFormat("Open Risk: $%.1f / $%.1f max  |  Lock +%.1fR@%.1fR  |  Master: 100K#1 | Copy: 100K#2 0.6x",
         curOpenRisk, maxSimRisk, InpEaProfitLockR, InpEaProfitLockTrigR),
      cHead, 7);
   if(TimeLocal() - eaLastHudDraw >= 1)
   {
      eaLastHudDraw = TimeLocal();
      ChartRedraw(0);
   }
}

void CancelEaOrdersByComment(string sym, string matchSub)
{
   for(int i = OrdersTotal() - 1; i >= 0; i--)
   {
      ulong tk = OrderGetTicket(i);
      if(tk == 0 || OrderGetString(ORDER_SYMBOL) != sym) continue;
      ulong magic = (ulong)OrderGetInteger(ORDER_MAGIC);
      string cmt = OrderGetString(ORDER_COMMENT);
      if(!IsEaTag(magic, cmt)) continue;
      if(matchSub == "" || StringFind(cmt, matchSub) >= 0)
         eaTrade.OrderDelete(tk);
   }
}

bool IsAllowedEaDay(int dow)
{
   string spec = InpEaAllowedDays;
   StringTrimLeft(spec);
   StringTrimRight(spec);
   if(spec == "") return true;
   string dStr = IntegerToString(dow);
   return (StringFind("," + spec + ",", "," + dStr + ",") >= 0);
}

void RunFiveEmaEa()
{
   if(!InpFiveEmaEaEnabled) return;
   string sym = InpEaSymbol;
   if(!SymbolSelect(sym, true)) return;
   ENUM_TIMEFRAMES shortTf = EaTfFromMinutes(InpEaShortTfMin);
   ENUM_TIMEFRAMES buyTf   = EaTfFromMinutes(InpEaBuyTfMin);
   if(eaShortHandle == INVALID_HANDLE)    eaShortHandle    = iMA(sym, shortTf, InpEaEmaLen, 0, MODE_EMA, PRICE_CLOSE);
   if(eaBuyHandle == INVALID_HANDLE)      eaBuyHandle      = iMA(sym, buyTf, InpEaEmaLen, 0, MODE_EMA, PRICE_CLOSE);
   if(eaShortAtrHandle == INVALID_HANDLE) eaShortAtrHandle = iATR(sym, shortTf, 14);
   if(eaBuyAtrHandle == INVALID_HANDLE)   eaBuyAtrHandle   = iATR(sym, buyTf, 14);
   if(eaShortHandle == INVALID_HANDLE || eaBuyHandle == INVALID_HANDLE || eaShortAtrHandle == INVALID_HANDLE || eaBuyAtrHandle == INVALID_HANDLE) return;

   datetime gmtNow = TimeGMT();
   datetime istNow = gmtNow + 19800; // +05:30 IST
   MqlDateTime dt;
   TimeToStruct(istNow, dt);

   bool isWeekend = !IsAllowedEaDay(dt.day_of_week) || (InpEaWeekdaysOnly && (dt.day_of_week == 0 || dt.day_of_week == 6));
   int mDay = dt.hour * 60 + dt.min;
   bool inSession = InpEaAllHours || (dt.hour >= InpEaSessionStartHourIst && dt.hour < InpEaSessionEndHourIst);
   string todayIstStr = StringFormat("%04d-%02d-%02d", dt.year, dt.mon, dt.day);
   bool eaManualPause = false, eaStoppedToday = false;
   bool ema5LiveEnabled = InpFiveEmaEaEnabled;
   double ema5LiveRisk = InpEaRiskUsd;
   bool liqDummyEnabled = InpLiqSweepEaEnabled;
   double liqDummyRisk = InpLiqRiskUsd;
   bool orbDummyEnabled = InpOrbEaEnabled;
   double orbDummyRisk = InpOrbRiskUsd;
   ReadEaPauseFlags(todayIstStr, eaManualPause, eaStoppedToday, ema5LiveEnabled, ema5LiveRisk, liqDummyEnabled, liqDummyRisk, orbDummyEnabled, orbDummyRisk);
   ema5LiveRiskHud = ema5LiveRisk;
   bool eaPausedNow = eaManualPause || eaStoppedToday || !ema5LiveEnabled;

   int entriesToday = 0;
   int lossesToday = 0;
   int winsToday = 0;
   int beToday = 0;
   int openToday = 0;
   double realizedNetToday = 0.0;
   CountTodayEaStats(sym, gmtNow, entriesToday, lossesToday, winsToday, beToday, openToday, realizedNetToday);
   bool dailyBlocked = (InpEaDailyMax > 0 && entriesToday >= InpEaDailyMax) ||
                       (InpEaDailyMaxLosses > 0 && lossesToday >= InpEaDailyMaxLosses);

   int digits = (int)SymbolInfoInteger(sym, SYMBOL_DIGITS);
   double minLot = SymbolInfoDouble(sym, SYMBOL_VOLUME_MIN);
   double lotStep = SymbolInfoDouble(sym, SYMBOL_VOLUME_STEP);
   double bidNow = SymbolInfoDouble(sym, SYMBOL_BID);
   double askNow = SymbolInfoDouble(sym, SYMBOL_ASK);
   double liveSpreadPts = (bidNow > 0.0 && askNow >= bidNow) ? (askNow - bidNow) : 0.0;

   // Manage open EA position: instant live-tick Profit-Lock and optional BE
   bool hasOpen = false;
   double floatPnlToday = 0.0;
   double posFloatR = 0.0;
   string posSummary = "NONE";
   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      ulong pt = PositionGetTicket(i);
      if(pt == 0 || PositionGetString(POSITION_SYMBOL) != sym) continue;
      if(!IsEaTag((ulong)PositionGetInteger(POSITION_MAGIC), PositionGetString(POSITION_COMMENT))) continue;
      hasOpen = true;
      double ep = PositionGetDouble(POSITION_PRICE_OPEN);
      double sl = PositionGetDouble(POSITION_SL);
      double tp = PositionGetDouble(POSITION_TP);
      double vol = PositionGetDouble(POSITION_VOLUME);
      long ptype = PositionGetInteger(POSITION_TYPE);
      floatPnlToday += PositionGetDouble(POSITION_PROFIT) + PositionGetDouble(POSITION_SWAP);
      double rrNet = MathMax(0.1, InpEaRewardRisk - InpEaTpTrimR);
      double rawRisk = (ep > 0 && tp > 0) ? (MathAbs(tp - ep) / rrNet) : MathAbs(ep - sl);
      double initRisk = (ep > 0 && tp > 0) ? (rawRisk * (1.0 + InpEaSlCushionR)) : MathAbs(ep - sl);
      if(initRisk <= 0) continue;
      double curPrice = (ptype == POSITION_TYPE_BUY) ? bidNow : askNow;
      double favR = ((ptype == POSITION_TYPE_BUY) ? (curPrice - ep) : (ep - curPrice)) / initRisk;
      posFloatR = favR;
      posSummary = StringFormat("OPEN %s %.2f @ %s | SL %s", (ptype == POSITION_TYPE_BUY ? "BUY" : "SELL"), vol, DoubleToString(ep, digits), DoubleToString(sl, digits));
      if(InpEaProfitLockTrigR > 0.0 && favR >= InpEaProfitLockTrigR)
      {
         double lockSl = NormalizeDouble((ptype == POSITION_TYPE_BUY) ? (ep + InpEaProfitLockR * initRisk) : (ep - InpEaProfitLockR * initRisk), digits);
         if((ptype == POSITION_TYPE_BUY && sl < lockSl - _Point) || (ptype == POSITION_TYPE_SELL && (sl == 0.0 || sl > lockSl + _Point)))
         {
            if(eaTrade.PositionModify(pt, lockSl, tp))
               Alert("BTC Lab EA: Profit-Lock +", DoubleToString(InpEaProfitLockR, 2), "R on ", sym, " SL -> ", DoubleToString(lockSl, digits));
         }
      }
      else if(InpEaBeTriggerR > 0.0 && favR >= InpEaBeTriggerR)
      {
         double beSl = NormalizeDouble(ep, digits);
         if((ptype == POSITION_TYPE_BUY && sl < beSl - _Point) || (ptype == POSITION_TYPE_SELL && (sl == 0.0 || sl > beSl + _Point)))
         {
            if(eaTrade.PositionModify(pt, beSl, tp))
               Alert("BTC Lab EA: BE moved on ", sym, " to ", DoubleToString(beSl, digits));
         }
      }
   }
   if(hasOpen)
   {
      // OCO: once 1 position fires, cancel any remaining pending EMA5-EA orders
      CancelEaOrdersByComment(sym, "");
   }

   // Cancel expired / weekend / daily-capped pending orders independently by side
   for(int i = OrdersTotal() - 1; i >= 0; i--)
   {
      ulong tk = OrderGetTicket(i);
      if(tk == 0 || OrderGetString(ORDER_SYMBOL) != sym) continue;
      ulong magic = (ulong)OrderGetInteger(ORDER_MAGIC);
      string cmt = OrderGetString(ORDER_COMMENT);
      if(!IsEaTag(magic, cmt)) continue;
      datetime setupT = (datetime)OrderGetInteger(ORDER_TIME_SETUP);
      bool isSellOrd = (StringFind(cmt, "SELL") >= 0 || OrderGetInteger(ORDER_TYPE) == ORDER_TYPE_SELL_STOP);
      datetime sideExp = isSellOrd ? eaShortExpTime : eaBuyExpTime;
      if(sideExp <= 0 && InpEaExpiryBars > 0)
         sideExp = setupT + PeriodSeconds(isSellOrd ? shortTf : buyTf) * (InpEaExpiryBars + 1);
      if(hasOpen || isWeekend || !inSession || dailyBlocked || eaPausedNow || (sideExp > 0 && TimeCurrent() >= sideExp))
         eaTrade.OrderDelete(tk);
   }

   // Match the backtest: spread is the configured fixed execution assumption,
   // not a second live-spread filter.
   bool allowNewEntries = (!hasOpen && !isWeekend && inSession && !dailyBlocked && !eaPausedNow);

   // Evaluate Short TF closed bar + live bar telemetry
   bool sNoTouch = false, sAtrOk = false, sBodyOk = false, sLiveNoTouch = false;
   double sEmaVal = 0.0, sGapPts = 0.0, sRangePts = 0.0, sAtrMult = 0.0, sBodyPct = 0.0, sLiveBodyPct = 0.0;
   string sStatus = "WAIT";
   int sSecsLeft = MathMax(0, PeriodSeconds(shortTf) - (int)(TimeCurrent() % PeriodSeconds(shortTf)));
   MqlRates sRates[];
   double sEma[], sAtr[];
   if(CopyRates(sym, shortTf, 1, 1, sRates) == 1 && CopyBuffer(eaShortHandle, 0, 1, 1, sEma) == 1 && CopyBuffer(eaShortAtrHandle, 0, 1, 1, sAtr) == 1)
   {
      double rawRisk = sRates[0].high - sRates[0].low;
      sEmaVal   = sEma[0];
      sGapPts   = sRates[0].low - sEma[0];
      sRangePts = rawRisk;
      sNoTouch  = (sRates[0].low > sEma[0] && sRates[0].close > sEma[0]);
      sAtrMult = (rawRisk > 0.0 && sAtr[0] > 0.0) ? (rawRisk / sAtr[0]) : 0.0;
      sAtrOk   = (sAtr[0] > 0.0) &&
                 (InpEaMinAtrMult <= 0.0 || rawRisk >= InpEaMinAtrMult * sAtr[0]) &&
                 (InpEaMaxAtrMult <= 0.0 || rawRisk <= InpEaMaxAtrMult * sAtr[0]);
      sBodyPct = (rawRisk > 0.0) ? (MathAbs(sRates[0].close - sRates[0].open) / rawRisk) : 0.0;
      sBodyOk  = (InpEaMinBodyPct <= 0.0 || sBodyPct >= InpEaMinBodyPct);
      if(!sNoTouch) sStatus = "WAIT_EMA";
      else if(!sAtrOk) sStatus = "FAIL_ATR";
      else if(!sBodyOk) sStatus = "FAIL_BODY";
      else sStatus = "PASS";

      if(allowNewEntries && sRates[0].time != eaLastShortBar && sNoTouch)
      {
         eaLastShortBar = sRates[0].time;
         if(rawRisk > 0 && sAtrOk && sBodyOk)
         {
            CancelEaOrdersByComment(sym, "SELL");
            double entry = NormalizeDouble(sRates[0].low, digits);
            double sl = NormalizeDouble(sRates[0].high + InpEaSpreadPts + InpEaSlCushionR * rawRisk, digits);
            double tp = NormalizeDouble((sRates[0].low - rawRisk * InpEaRewardRisk) + InpEaSpreadPts + InpEaTpTrimR * rawRisk, digits);
            double lots = EaLotsForRiskCustom(ORDER_TYPE_SELL, sym, entry, sl, ema5LiveRisk);
            if(tp < entry && sl > entry && eaTrade.SellStop(lots, entry, sym, sl, tp, ORDER_TIME_GTC, 0, "EMA5-EA-SELL"))
            {
               eaShortExpTime = sRates[0].time + PeriodSeconds(shortTf) * (InpEaExpiryBars + 1);
               Alert("BTC Lab EA: SELL_STOP ", DoubleToString(lots, 2), " ", sym, " @ ", DoubleToString(entry, digits), " SL ", DoubleToString(sl, digits), " TP ", DoubleToString(tp, digits));
            }
         }
      }
   }
   MqlRates sLiveR[];
   double sLiveEma[];
   if(CopyRates(sym, shortTf, 0, 1, sLiveR) == 1 && CopyBuffer(eaShortHandle, 0, 0, 1, sLiveEma) == 1)
   {
      double lr = sLiveR[0].high - sLiveR[0].low;
      sLiveNoTouch = (sLiveR[0].low > sLiveEma[0] && sLiveR[0].close > sLiveEma[0]);
      sLiveBodyPct = (lr > 0.0) ? (MathAbs(sLiveR[0].close - sLiveR[0].open) / lr) : 0.0;
   }

   // Evaluate Buy TF closed bar + live bar telemetry
   bool bNoTouch = false, bAtrOk = false, bBodyOk = false, bLiveNoTouch = false;
   double bEmaVal = 0.0, bGapPts = 0.0, bRangePts = 0.0, bAtrMult = 0.0, bBodyPct = 0.0, bLiveBodyPct = 0.0;
   string bStatus = "WAIT";
   int bSecsLeft = MathMax(0, PeriodSeconds(buyTf) - (int)(TimeCurrent() % PeriodSeconds(buyTf)));
   MqlRates bRates[];
   double bEma[], bAtr[];
   if(CopyRates(sym, buyTf, 1, 1, bRates) == 1 && CopyBuffer(eaBuyHandle, 0, 1, 1, bEma) == 1 && CopyBuffer(eaBuyAtrHandle, 0, 1, 1, bAtr) == 1)
   {
      double rawRisk = bRates[0].high - bRates[0].low;
      bEmaVal   = bEma[0];
      bGapPts   = bEma[0] - bRates[0].high;
      bRangePts = rawRisk;
      bNoTouch  = (bRates[0].high < bEma[0] && bRates[0].close < bEma[0]);
      bAtrMult = (rawRisk > 0.0 && bAtr[0] > 0.0) ? (rawRisk / bAtr[0]) : 0.0;
      bAtrOk   = (bAtr[0] > 0.0) &&
                 (InpEaMinAtrMult <= 0.0 || rawRisk >= InpEaMinAtrMult * bAtr[0]) &&
                 (InpEaMaxAtrMult <= 0.0 || rawRisk <= InpEaMaxAtrMult * bAtr[0]);
      bBodyPct = (rawRisk > 0.0) ? (MathAbs(bRates[0].close - bRates[0].open) / rawRisk) : 0.0;
      bBodyOk  = (InpEaMinBodyPct <= 0.0 || bBodyPct >= InpEaMinBodyPct);
      if(!bNoTouch) bStatus = "WAIT_EMA";
      else if(!bAtrOk) bStatus = "FAIL_ATR";
      else if(!bBodyOk) bStatus = "FAIL_BODY";
      else bStatus = "PASS";

      if(allowNewEntries && bRates[0].time != eaLastBuyBar && bNoTouch)
      {
         eaLastBuyBar = bRates[0].time;
         if(rawRisk > 0 && bAtrOk && bBodyOk)
         {
            CancelEaOrdersByComment(sym, "BUY");
            double entry = NormalizeDouble(bRates[0].high + InpEaSpreadPts, digits);
            double sl = NormalizeDouble(bRates[0].low - InpEaSlCushionR * rawRisk, digits);
            double tp = NormalizeDouble(bRates[0].high + rawRisk * InpEaRewardRisk - InpEaTpTrimR * rawRisk, digits);
            double lots = EaLotsForRiskCustom(ORDER_TYPE_BUY, sym, entry, sl, ema5LiveRisk);
            if(tp > entry && sl < entry && eaTrade.BuyStop(lots, entry, sym, sl, tp, ORDER_TIME_GTC, 0, "EMA5-EA-BUY"))
            {
               eaBuyExpTime = bRates[0].time + PeriodSeconds(buyTf) * (InpEaExpiryBars + 1);
               Alert("BTC Lab EA: BUY_STOP ", DoubleToString(lots, 2), " ", sym, " @ ", DoubleToString(entry, digits), " SL ", DoubleToString(sl, digits), " TP ", DoubleToString(tp, digits));
            }
         }
      }
   }
   MqlRates bLiveR[];
   double bLiveEma[];
   if(CopyRates(sym, buyTf, 0, 1, bLiveR) == 1 && CopyBuffer(eaBuyHandle, 0, 0, 1, bLiveEma) == 1)
   {
      double lr = bLiveR[0].high - bLiveR[0].low;
      bLiveNoTouch = (bLiveR[0].high < bLiveEma[0] && bLiveR[0].close < bLiveEma[0]);
      bLiveBodyPct = (lr > 0.0) ? (MathAbs(bLiveR[0].close - bLiveR[0].open) / lr) : 0.0;
   }

   string orderSummary = "NONE";
   for(int i = 0; i < OrdersTotal(); i++)
   {
      ulong tk = OrderGetTicket(i);
      if(tk == 0 || OrderGetString(ORDER_SYMBOL) != sym) continue;
      ulong magic = (ulong)OrderGetInteger(ORDER_MAGIC);
      string cmt = OrderGetString(ORDER_COMMENT);
      if(!IsEaTag(magic, cmt)) continue;
      bool isSellOrd = (OrderGetInteger(ORDER_TYPE) == ORDER_TYPE_SELL_STOP);
      if(isSellOrd) sStatus = "ARMED"; else bStatus = "ARMED";
      orderSummary = StringFormat("ARMED %s %.2f @ %s", isSellOrd ? "SELL_STOP" : "BUY_STOP", OrderGetDouble(ORDER_VOLUME_CURRENT), DoubleToString(OrderGetDouble(ORDER_PRICE_OPEN), digits));
      break;
   }

   string windowState = eaStoppedToday ? "STOPPED_TODAY" : (eaManualPause ? "PAUSED" : (!ema5LiveEnabled ? "RUNNER_OFF" : (isWeekend ? "WEEKEND_SKIP" : (!inSession ? "OUT_SESSION" : (dailyBlocked ? "DAILY_CAP" : "ACTIVE")))));

   string hudP1 = StringFormat(
      "{\"enabled\":true,\"windowState\":\"%s\",\"entriesToday\":%d,\"maxEntries\":%d,\"lossesToday\":%d,\"maxLosses\":%d,\"winsToday\":%d,\"beToday\":%d,\"openToday\":%d,\"realizedNetToday\":%.2f,\"floatPnlToday\":%.2f,\"posFloatR\":%.2f,\"liveSpreadPts\":%.2f",
      windowState, entriesToday, InpEaDailyMax, lossesToday, InpEaDailyMaxLosses, winsToday, beToday, openToday, realizedNetToday, floatPnlToday, posFloatR, liveSpreadPts
   );
   string hudP2 = StringFormat(
      ",\"sNoTouch\":%s,\"sAtrMult\":%.2f,\"sAtrOk\":%s,\"sBodyPct\":%.1f,\"sBodyOk\":%s,\"sStatus\":\"%s\",\"sLiveNoTouch\":%s,\"sLiveBodyPct\":%.1f,\"sSecsLeft\":%d",
      sNoTouch ? "true" : "false", sAtrMult, sAtrOk ? "true" : "false", sBodyPct * 100.0, sBodyOk ? "true" : "false", sStatus, sLiveNoTouch ? "true" : "false", sLiveBodyPct * 100.0, sSecsLeft
   );
   string hudP3 = StringFormat(
      ",\"bNoTouch\":%s,\"bAtrMult\":%.2f,\"bAtrOk\":%s,\"bBodyPct\":%.1f,\"bBodyOk\":%s,\"bStatus\":\"%s\",\"bLiveNoTouch\":%s,\"bLiveBodyPct\":%.1f,\"bSecsLeft\":%d,\"orderSummary\":\"%s\",\"posSummary\":\"%s\",\"lockTrigR\":%.2f,\"lockProfitR\":%.2f",
      bNoTouch ? "true" : "false", bAtrMult, bAtrOk ? "true" : "false", bBodyPct * 100.0, bBodyOk ? "true" : "false", bStatus, bLiveNoTouch ? "true" : "false", bLiveBodyPct * 100.0, bSecsLeft,
      JsonEscape(orderSummary), JsonEscape(posSummary), InpEaProfitLockTrigR, InpEaProfitLockR
   );
   string hudP4 = StringFormat(
      ",\"sEmaVal\":%.2f,\"sGapPts\":%.2f,\"sRangePts\":%.2f,\"bEmaVal\":%.2f,\"bGapPts\":%.2f,\"bRangePts\":%.2f,\"eaPaused\":%s,\"eaStoppedToday\":%s,\"liqStatus\":\"%s\",\"orbStatus\":\"%s\"}",
      sEmaVal, sGapPts, sRangePts, bEmaVal, bGapPts, bRangePts,
      eaManualPause ? "true" : "false", eaStoppedToday ? "true" : "false",
      JsonEscape(liqStatusText), JsonEscape(orbStatusText)
   );
   eaHudJson = hudP1 + hudP2 + hudP3 + hudP4;

   UpdateChartHud(
      windowState, entriesToday, winsToday, lossesToday, beToday, openToday,
      realizedNetToday, floatPnlToday, liveSpreadPts,
      sNoTouch, sEmaVal, sGapPts, sRangePts, sAtrMult, sAtrOk, sBodyPct, sBodyOk, sStatus,
      sLiveNoTouch, sLiveBodyPct, sSecsLeft,
      bNoTouch, bEmaVal, bGapPts, bRangePts, bAtrMult, bAtrOk, bBodyPct, bBodyOk, bStatus,
      bLiveNoTouch, bLiveBodyPct, bSecsLeft,
      orderSummary, posSummary, posFloatR
   );
}

void CountTodayLiqStats(
   string sym, datetime gmtNow,
   int &entriesOut, int &winsOut, int &lossesOut, int &openOut, double &realizedNetOut
)
{
   entriesOut = 0;
   winsOut = 0;
   lossesOut = 0;
   openOut = 0;
   realizedNetOut = 0.0;
   datetime istDayStartGmt = ((gmtNow + 19800) / 86400) * 86400 - 19800;
   int offsetSec = (int)(TimeCurrent() - TimeGMT());
   datetime dayStartServer = istDayStartGmt + offsetSec;

   ulong posIds[];
   double posNet[];
   bool posHasOut[];
   int posCount = 0;

   if(HistorySelect(dayStartServer, TimeCurrent() + 3600))
   {
      int dTotal = HistoryDealsTotal();
      for(int i = 0; i < dTotal; i++)
      {
         ulong dTicket = HistoryDealGetTicket(i);
         if(dTicket == 0) continue;
         if(HistoryDealGetString(dTicket, DEAL_SYMBOL) != sym) continue;
         long entryType = HistoryDealGetInteger(dTicket, DEAL_ENTRY);
         ulong magic = (ulong)HistoryDealGetInteger(dTicket, DEAL_MAGIC);
         string cmt = HistoryDealGetString(dTicket, DEAL_COMMENT);
         ulong pid = (ulong)HistoryDealGetInteger(dTicket, DEAL_POSITION_ID);
         if(pid == 0) continue;
         int idx = -1;
         for(int k = 0; k < posCount; k++) { if(posIds[k] == pid) { idx = k; break; } }
         double dProfit = HistoryDealGetDouble(dTicket, DEAL_PROFIT);
         double dCost   = HistoryDealGetDouble(dTicket, DEAL_COMMISSION) + HistoryDealGetDouble(dTicket, DEAL_SWAP);
         if(entryType == DEAL_ENTRY_IN && IsLiqTag(magic, cmt))
         {
            if(idx < 0)
            {
               ArrayResize(posIds, posCount + 1);
               ArrayResize(posNet, posCount + 1);
               ArrayResize(posHasOut, posCount + 1);
               posIds[posCount] = pid;
               posNet[posCount] = dCost;
               posHasOut[posCount] = false;
               posCount++;
            }
         }
         else if(entryType == DEAL_ENTRY_OUT && (idx >= 0 || magic == InpLiqMagic))
         {
            if(idx < 0)
            {
               ArrayResize(posIds, posCount + 1);
               ArrayResize(posNet, posCount + 1);
               ArrayResize(posHasOut, posCount + 1);
               posIds[posCount] = pid;
               posNet[posCount] = 0.0;
               posHasOut[posCount] = false;
               idx = posCount++;
            }
            posNet[idx] += dProfit + dCost;
            posHasOut[idx] = true;
         }
      }
   }
   entriesOut = posCount;
   for(int k = 0; k < posCount; k++)
   {
      realizedNetOut += posNet[k];
      if(!posHasOut[k]) { openOut++; continue; }
      if(posNet[k] > 1e-6) winsOut++;
      else if(posNet[k] < -1e-6) lossesOut++;
   }
   for(int i = 0; i < PositionsTotal(); i++)
   {
      ulong pt = PositionGetTicket(i);
      if(pt == 0 || PositionGetString(POSITION_SYMBOL) != sym) continue;
      if(!IsLiqTag((ulong)PositionGetInteger(POSITION_MAGIC), PositionGetString(POSITION_COMMENT))) continue;
      if((datetime)PositionGetInteger(POSITION_TIME) < dayStartServer) continue;
      ulong pid = (ulong)PositionGetInteger(POSITION_IDENTIFIER);
      bool seen = false;
      for(int k = 0; k < posCount; k++) { if(posIds[k] == pid) { seen = true; break; } }
      if(!seen) { entriesOut++; openOut++; }
   }
}

void CancelLiqOrders(string sym)
{
   for(int i = OrdersTotal() - 1; i >= 0; i--)
   {
      ulong tk = OrderGetTicket(i);
      if(tk == 0 || OrderGetString(ORDER_SYMBOL) != sym) continue;
      if(!IsLiqTag((ulong)OrderGetInteger(ORDER_MAGIC), OrderGetString(ORDER_COMMENT))) continue;
      liqTrade.OrderDelete(tk);
   }
}

// Parallel Runner 2: NDX100 60m Structural-SL Liquidity Sweep
// Rules: 60m bar[1] sweeps bar[2] high/low and closes inside (strict=false -> >=/<=)
// HTF filter: 60m bar[1] close vs 60m EMA50
// SL: sweep candle wick (+spread on shorts) | TP: 5.0R | Lock +1.5R @ +2.0R
// Expiry: 1 bar (60m) | Max 2/day, stop after 1W | 00-24 IST Mon-Fri
void RunLiqSweep60mEa()
{
   string sym = InpLiqSymbol;
   if(!SymbolSelect(sym, true)) return;
   if(liqHtfEmaHandle == INVALID_HANDLE)
      liqHtfEmaHandle = iMA(sym, PERIOD_H1, InpLiqHtfEmaLen, 0, MODE_EMA, PRICE_CLOSE);
   if(liqHtfEmaHandle == INVALID_HANDLE) return;

   datetime gmtNow = TimeGMT();
   datetime istNow = gmtNow + 19800;
   MqlDateTime dt;
   TimeToStruct(istNow, dt);
   bool isWeekend = (dt.day_of_week == 0 || dt.day_of_week == 6);
   string todayIstStr = StringFormat("%04d-%02d-%02d", dt.year, dt.mon, dt.day);

   bool manualPause = false, stoppedToday = false;
   bool ema5LiveOn = InpFiveEmaEaEnabled; double ema5LiveRisk = InpEaRiskUsd;
   bool liqLiveOn = InpLiqSweepEaEnabled; double liqLiveRisk = InpLiqRiskUsd;
   bool orbDummyOn = InpOrbEaEnabled; double orbDummyR = InpOrbRiskUsd;
   ReadEaPauseFlags(todayIstStr, manualPause, stoppedToday, ema5LiveOn, ema5LiveRisk, liqLiveOn, liqLiveRisk, orbDummyOn, orbDummyR);
   bool liqPaused = manualPause || stoppedToday || !liqLiveOn;

   int entriesToday = 0, winsToday = 0, lossesToday = 0, openToday = 0;
   double realizedNet = 0.0;
   CountTodayLiqStats(sym, gmtNow, entriesToday, winsToday, lossesToday, openToday, realizedNet);
   bool dailyBlocked = (InpLiqDailyMax > 0 && entriesToday >= InpLiqDailyMax) ||
                       (InpLiqStopAfterWin && winsToday > 0);

   int digits = (int)SymbolInfoInteger(sym, SYMBOL_DIGITS);
   double bidNow = SymbolInfoDouble(sym, SYMBOL_BID);
   double askNow = SymbolInfoDouble(sym, SYMBOL_ASK);

   // Manage open LIQ60 positions: live-tick Profit-Lock +1.5R @ +2.0R (stays active even if paused)
   bool hasOpen = false;
   double liqFloatPnl = 0.0;
   string openStr = "";
   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      ulong pt = PositionGetTicket(i);
      if(pt == 0 || PositionGetString(POSITION_SYMBOL) != sym) continue;
      if(!IsLiqTag((ulong)PositionGetInteger(POSITION_MAGIC), PositionGetString(POSITION_COMMENT))) continue;
      hasOpen = true;
      liqFloatPnl += PositionGetDouble(POSITION_PROFIT) + PositionGetDouble(POSITION_SWAP);
      double ep = PositionGetDouble(POSITION_PRICE_OPEN);
      double sl = PositionGetDouble(POSITION_SL);
      double tp = PositionGetDouble(POSITION_TP);
      long ptype = PositionGetInteger(POSITION_TYPE);
      double initRisk = (ep > 0.0 && tp > 0.0 && InpLiqRewardRisk > 0.0) ? (MathAbs(tp - ep) / InpLiqRewardRisk) : MathAbs(ep - sl);
      if(initRisk <= 0.0) continue;
      double curPrice = (ptype == POSITION_TYPE_BUY) ? bidNow : askNow;
      double favR = ((ptype == POSITION_TYPE_BUY) ? (curPrice - ep) : (ep - curPrice)) / initRisk;
      openStr = StringFormat("OPEN %s %+.2fR", (ptype == POSITION_TYPE_BUY ? "B" : "S"), favR);
      if(InpLiqProfitLockTrigR > 0.0 && favR >= InpLiqProfitLockTrigR)
      {
         double lockSl = NormalizeDouble((ptype == POSITION_TYPE_BUY) ? (ep + InpLiqProfitLockR * initRisk) : (ep - InpLiqProfitLockR * initRisk), digits);
         if((ptype == POSITION_TYPE_BUY && sl < lockSl - _Point) || (ptype == POSITION_TYPE_SELL && (sl == 0.0 || sl > lockSl + _Point)))
         {
            if(liqTrade.PositionModify(pt, lockSl, tp))
               Alert("BTC Lab LIQ60: Profit-Lock +", DoubleToString(InpLiqProfitLockR, 2), "R on ", sym, " SL -> ", DoubleToString(lockSl, digits));
         }
      }
   }
   if(hasOpen) CancelLiqOrders(sym);

   // Cancel expired / paused / daily-capped / weekend pending LIQ60 orders
   string armStr = "";
   for(int i = OrdersTotal() - 1; i >= 0; i--)
   {
      ulong tk = OrderGetTicket(i);
      if(tk == 0 || OrderGetString(ORDER_SYMBOL) != sym) continue;
      if(!IsLiqTag((ulong)OrderGetInteger(ORDER_MAGIC), OrderGetString(ORDER_COMMENT))) continue;
      datetime setupT = (datetime)OrderGetInteger(ORDER_TIME_SETUP);
      datetime expT = liqExpTime;
      if(expT <= 0 && InpLiqExpiryBars > 0) expT = setupT + 3600 * (InpLiqExpiryBars + 1);
      if(hasOpen || isWeekend || dailyBlocked || liqPaused || (expT > 0 && TimeCurrent() >= expT))
         liqTrade.OrderDelete(tk);
      else
         armStr = StringFormat("ARMED %s@%s", (OrderGetInteger(ORDER_TYPE) == ORDER_TYPE_BUY_STOP ? "B" : "S"), DoubleToString(OrderGetDouble(ORDER_PRICE_OPEN), digits));
   }

   bool allowNew = (!hasOpen && !isWeekend && !dailyBlocked && !liqPaused);
   string trendStr = "WT";
   MqlRates r[];
   double ema[];
   if(CopyRates(sym, PERIOD_H1, 1, 2, r) == 2 && CopyBuffer(liqHtfEmaHandle, 0, 1, 1, ema) == 1)
   {
      ArraySetAsSeries(r, false);
      // With CopyRates as-series=false: r[0] = bar[2] (prev), r[1] = bar[1] (just closed)
      double ph = r[0].high, pl = r[0].low;
      double hh = r[1].high, ll = r[1].low, cc = r[1].close;
      double ema50 = ema[0];
      trendStr = (cc > ema50) ? "UP" : ((cc < ema50) ? "DN" : "EQ");
      if(allowNew && r[1].time != liqLastBar)
      {
         bool inside = InpLiqStrictInside ? (cc > pl && cc < ph) : (cc >= pl && cc <= ph);
         bool sSw = inside && hh > ph && ll > pl && (cc < ema50) && (ll > pl);
         bool lSw = inside && ll < pl && hh < ph && (cc > ema50) && (hh < ph);
         liqLastBar = r[1].time;
         if(sSw || lSw)
         {
            Print("LIQ60 eval bar ", TimeToString(r[1].time), " ", (sSw ? "SHORT" : "LONG"),
                  " H=", hh, " L=", ll, " C=", cc, " pH=", ph, " pL=", pl, " EMA50=", ema50);
            CancelLiqOrders(sym);
            double entry = sSw ? NormalizeDouble(ll, digits) : NormalizeDouble(hh + InpLiqSpreadPts, digits);
            double sl    = sSw ? NormalizeDouble(hh + InpLiqSpreadPts, digits) : NormalizeDouble(ll, digits);
            double rpu   = sSw ? (sl - entry) : (entry - sl);
            double minRiskPts = MathMax(InpLiqSpreadPts * 2.0, entry * 0.0003);
            if(rpu >= minRiskPts)
            {
               double tp = sSw ? NormalizeDouble(entry - rpu * InpLiqRewardRisk, digits)
                               : NormalizeDouble(entry + rpu * InpLiqRewardRisk, digits);
               double lots = EaLotsForRiskCustom(sSw ? ORDER_TYPE_SELL : ORDER_TYPE_BUY, sym, entry, sl, liqLiveRisk);
               if(lots > 0.0)
               {
                  bool ok = sSw
                     ? liqTrade.SellStop(lots, entry, sym, sl, tp, ORDER_TIME_GTC, 0, "LIQ60-EA-SELL")
                     : liqTrade.BuyStop(lots, entry, sym, sl, tp, ORDER_TIME_GTC, 0, "LIQ60-EA-BUY");
                  if(ok)
                  {
                     liqExpTime = r[1].time + 3600 * (InpLiqExpiryBars + 1);
                     armStr = StringFormat("ARMED %s@%s", (sSw ? "S" : "B"), DoubleToString(entry, digits));
                     Print("LIQ60 PLACED ", armStr, " lots=", lots, " SL=", sl, " TP=", tp);
                     Alert("BTC Lab LIQ60: ", (sSw ? "SELL_STOP " : "BUY_STOP "), DoubleToString(lots, 2), " ", sym,
                           " @ ", DoubleToString(entry, digits), " SL ", DoubleToString(sl, digits), " TP ", DoubleToString(tp, digits));
                  }
                  else
                  {
                     Print("LIQ60 ORDER FAILED retcode=", liqTrade.ResultRetcode(), " ", liqTrade.ResultRetcodeDescription(),
                           " entry=", entry, " sl=", sl, " tp=", tp, " lots=", lots);
                  }
               }
               else
               {
                  Print("LIQ60 SKIP: lots<=0 risk=", liqLiveRisk, " entry=", entry, " sl=", sl);
               }
            }
            else
            {
               Print("LIQ60 SKIP: rpu=", rpu, " < minRiskPts=", minRiskPts);
            }
         }
         else
         {
            Print("LIQ60 bar ", TimeToString(r[1].time), " no-sweep: H=", hh, " L=", ll, " C=", cc,
                  " pH=", ph, " pL=", pl, " EMA50=", DoubleToString(ema50, digits));
         }
      }
   }

   string st = stoppedToday ? "STOP_DAY" : (manualPause ? "PAUSED" : (!liqLiveOn ? "OFF" : (isWeekend ? "WKND" : (dailyBlocked ? "CAP" : "ACTIVE"))));
   string tail = (openStr != "") ? openStr : ((armStr != "") ? armStr : trendStr);
   liqStatusText = StringFormat("%-6s | %d/%d W%d | R$%.0f | %s", st, entriesToday, InpLiqDailyMax, winsToday, liqLiveRisk, tail);
   liqStateHud = st;
   liqRiskHud = liqLiveRisk;
   liqEntriesHud = entriesToday;
   liqWinsHud = winsToday;
   liqLossesHud = lossesToday;
   liqOpenHud = openToday;
   liqRealizedHud = realizedNet;
   liqFloatHud = liqFloatPnl;
   if(openStr != "") liqWaitHud = openStr;
   else if(armStr != "") liqWaitHud = armStr;
   else if(stoppedToday) liqWaitHud = "Paused Today";
   else if(manualPause) liqWaitHud = "Manual Pause";
   else if(!liqLiveOn) liqWaitHud = "Disabled";
   else if(isWeekend) liqWaitHud = "Monday Open";
   else if(dailyBlocked) liqWaitHud = (InpLiqStopAfterWin && winsToday > 0) ? "1W Cap Done" : "Daily Cap Done";
   else liqWaitHud = StringFormat("H1 Sweep+EMA50 %s", trendStr);
}

int NyOffsetHoursUtc(datetime utcTime)
{
   MqlDateTime dt;
   TimeToStruct(utcTime, dt);
   if(dt.mon < 3 || dt.mon > 11) return -5;
   if(dt.mon > 3 && dt.mon < 11) return -4;
   MqlDateTime firstDt = dt;
   firstDt.day = 1; firstDt.hour = 0; firstDt.min = 0; firstDt.sec = 0;
   datetime firstSec = StructToTime(firstDt);
   MqlDateTime fCheck; TimeToStruct(firstSec, fCheck);
   int firstSun = 1 + ((7 - fCheck.day_of_week) % 7);
   if(dt.mon == 3)
   {
      int secondSun = firstSun + 7;
      MqlDateTime dst = dt; dst.day = secondSun; dst.hour = 7; dst.min = 0; dst.sec = 0;
      return (utcTime >= StructToTime(dst)) ? -4 : -5;
   }
   MqlDateTime dst = dt; dst.day = firstSun; dst.hour = 6; dst.min = 0; dst.sec = 0;
   return (utcTime >= StructToTime(dst)) ? -5 : -4;
}

void CancelOrbOrders(string sym)
{
   for(int i = OrdersTotal() - 1; i >= 0; i--)
   {
      ulong tk = OrderGetTicket(i);
      if(tk == 0 || OrderGetString(ORDER_SYMBOL) != sym) continue;
      if(!IsOrbTag((ulong)OrderGetInteger(ORDER_MAGIC), OrderGetString(ORDER_COMMENT))) continue;
      orbTrade.OrderDelete(tk);
   }
}

void CountTodayOrbStats(
   string sym, datetime sessStartGmt,
   int &outEntries, int &outWins, int &outLosses, int &outOpen, double &outRealized
)
{
   outEntries = 0; outWins = 0; outLosses = 0; outOpen = 0; outRealized = 0.0;
   if(!HistorySelect(sessStartGmt, TimeCurrent() + 60)) return;
   ulong posIds[];
   double posPnls[];
   bool posClosed[];
   int total = HistoryDealsTotal();
   for(int i = 0; i < total; i++)
   {
      ulong deal = HistoryDealGetTicket(i);
      if(deal == 0 || HistoryDealGetString(deal, DEAL_SYMBOL) != sym) continue;
      ulong magic = (ulong)HistoryDealGetInteger(deal, DEAL_MAGIC);
      string cmt = HistoryDealGetString(deal, DEAL_COMMENT);
      long entryType = HistoryDealGetInteger(deal, DEAL_ENTRY);
      ulong pid = (ulong)HistoryDealGetInteger(deal, DEAL_POSITION_ID);
      if(entryType == DEAL_ENTRY_IN && IsOrbTag(magic, cmt))
      {
         outEntries++;
         int sz = ArraySize(posIds);
         ArrayResize(posIds, sz + 1); ArrayResize(posPnls, sz + 1); ArrayResize(posClosed, sz + 1);
         posIds[sz] = pid;
         posPnls[sz] = HistoryDealGetDouble(deal, DEAL_COMMISSION) + HistoryDealGetDouble(deal, DEAL_SWAP);
         posClosed[sz] = false;
      }
      else if(entryType == DEAL_ENTRY_OUT)
      {
         for(int j = 0; j < ArraySize(posIds); j++)
         {
            if(posIds[j] == pid)
            {
               posPnls[j] += HistoryDealGetDouble(deal, DEAL_PROFIT) + HistoryDealGetDouble(deal, DEAL_COMMISSION) + HistoryDealGetDouble(deal, DEAL_SWAP);
               posClosed[j] = true;
               break;
            }
         }
      }
   }
   for(int j = 0; j < ArraySize(posIds); j++)
   {
      if(posClosed[j])
      {
         outRealized += posPnls[j];
         if(posPnls[j] > 0.01) outWins++;
         else if(posPnls[j] < -0.01) outLosses++;
      }
      else outOpen++;
   }
}

// Parallel Runner 3: NDX100 15m NY Open ORB Breakout (H1 EMA20, OPP SL, 3.0R, Lock +1.5R@2.0R)
void RunNyOrb15mEa()
{
   string sym = InpOrbSymbol;
   if(!SymbolSelect(sym, true)) return;
   if(orbHtfEmaHandle == INVALID_HANDLE)
      orbHtfEmaHandle = iMA(sym, PERIOD_H1, InpOrbHtfEmaLen, 0, MODE_EMA, PRICE_CLOSE);
   if(orbHtfEmaHandle == INVALID_HANDLE) return;

   datetime gmtNow = TimeGMT();
   datetime istNow = gmtNow + 19800;
   MqlDateTime istDt; TimeToStruct(istNow, istDt);
   string todayIstStr = StringFormat("%04d-%02d-%02d", istDt.year, istDt.mon, istDt.day);

   bool manualPause = false, stoppedToday = false;
   bool e5 = false, l6 = false, orbLiveOn = InpOrbEaEnabled;
   double r5 = 0.0, r6 = 0.0, orbLiveRisk = InpOrbRiskUsd;
   ReadEaPauseFlags(todayIstStr, manualPause, stoppedToday, e5, r5, l6, r6, orbLiveOn, orbLiveRisk);
   bool orbPaused = manualPause || stoppedToday || !orbLiveOn;

   // Compute today's NY 09:30 Open in UTC and Broker Server time
   int nyOff = NyOffsetHoursUtc(gmtNow);
   datetime nyNow = gmtNow + nyOff * 3600;
   MqlDateTime nyDt; TimeToStruct(nyNow, nyDt);
   bool isWeekend = (nyDt.day_of_week == 0 || nyDt.day_of_week == 6);
   MqlDateTime nyOpenDt = nyDt; nyOpenDt.hour = 9; nyOpenDt.min = 30; nyOpenDt.sec = 0;
   datetime nyOpenGmt = StructToTime(nyOpenDt) - nyOff * 3600;
   datetime orbEndGmt = nyOpenGmt + InpOrbRangeMin * 60;
   datetime sessEndGmt = nyOpenGmt + 390 * 60; // 16:00 NY
   int srvOffSec = (int)(TimeCurrent() - gmtNow);
   datetime nyOpenSrv = nyOpenGmt + srvOffSec;
   datetime orbEndSrv = orbEndGmt + srvOffSec;
   datetime sessEndSrv = sessEndGmt + srvOffSec;

   int digits = (int)SymbolInfoInteger(sym, SYMBOL_DIGITS);
   double bidNow = SymbolInfoDouble(sym, SYMBOL_BID);
   double askNow = SymbolInfoDouble(sym, SYMBOL_ASK);

   // Manage open ORB15 positions: live-tick Profit-Lock +1.5R @ +2.0R (stays active even if paused/after 16:00)
   bool hasOpen = false;
   double orbFloatPnl = 0.0;
   string openStr = "";
   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      ulong pt = PositionGetTicket(i);
      if(pt == 0 || PositionGetString(POSITION_SYMBOL) != sym) continue;
      if(!IsOrbTag((ulong)PositionGetInteger(POSITION_MAGIC), PositionGetString(POSITION_COMMENT))) continue;
      hasOpen = true;
      orbFloatPnl += PositionGetDouble(POSITION_PROFIT) + PositionGetDouble(POSITION_SWAP);
      double ep = PositionGetDouble(POSITION_PRICE_OPEN);
      double sl = PositionGetDouble(POSITION_SL);
      double tp = PositionGetDouble(POSITION_TP);
      long ptype = PositionGetInteger(POSITION_TYPE);
      double initRisk = (ep > 0.0 && tp > 0.0 && InpOrbRewardRisk > 0.0) ? (MathAbs(tp - ep) / InpOrbRewardRisk) : MathAbs(ep - sl);
      if(initRisk <= 0.0) continue;
      double curPrice = (ptype == POSITION_TYPE_BUY) ? bidNow : askNow;
      double favR = ((ptype == POSITION_TYPE_BUY) ? (curPrice - ep) : (ep - curPrice)) / initRisk;
      openStr = StringFormat("OPEN %s %+.2fR", (ptype == POSITION_TYPE_BUY ? "B" : "S"), favR);
      if(InpOrbProfitLockTrigR > 0.0 && favR >= InpOrbProfitLockTrigR)
      {
         double lockSl = NormalizeDouble((ptype == POSITION_TYPE_BUY) ? (ep + InpOrbProfitLockR * initRisk) : (ep - InpOrbProfitLockR * initRisk), digits);
         if((ptype == POSITION_TYPE_BUY && sl < lockSl - _Point) || (ptype == POSITION_TYPE_SELL && (sl == 0.0 || sl > lockSl + _Point)))
         {
            if(orbTrade.PositionModify(pt, lockSl, tp))
               Alert("BTC Lab ORB15: Profit-Lock +", DoubleToString(InpOrbProfitLockR, 2), "R on ", sym, " SL -> ", DoubleToString(lockSl, digits));
         }
      }
   }
   if(hasOpen) CancelOrbOrders(sym);

   int entriesToday = 0, winsToday = 0, lossesToday = 0, openToday = 0;
   double realizedNet = 0.0;
   CountTodayOrbStats(sym, nyOpenGmt, entriesToday, winsToday, lossesToday, openToday, realizedNet);
   bool dailyBlocked = (InpOrbDailyMax > 0 && entriesToday >= InpOrbDailyMax) || (InpOrbStopAfterWin && winsToday > 0);
   bool inSession = (!isWeekend && gmtNow >= orbEndGmt && gmtNow < sessEndGmt);

   // Cancel expired / out-of-session / paused pending ORB15 orders
   string armStr = "";
   for(int i = OrdersTotal() - 1; i >= 0; i--)
   {
      ulong tk = OrderGetTicket(i);
      if(tk == 0 || OrderGetString(ORDER_SYMBOL) != sym) continue;
      if(!IsOrbTag((ulong)OrderGetInteger(ORDER_MAGIC), OrderGetString(ORDER_COMMENT))) continue;
      datetime setupT = (datetime)OrderGetInteger(ORDER_TIME_SETUP);
      datetime expT = orbExpTime;
      if(expT <= 0) expT = setupT + InpOrbSigTfMin * 60 * (InpOrbExpiryBars + 1);
      if(hasOpen || !inSession || dailyBlocked || orbPaused || (expT > 0 && TimeCurrent() >= expT))
         orbTrade.OrderDelete(tk);
      else
         armStr = StringFormat("ARMED %s@%s", (OrderGetInteger(ORDER_TYPE) == ORDER_TYPE_BUY_STOP ? "B" : "S"), DoubleToString(OrderGetDouble(ORDER_PRICE_OPEN), digits));
   }

   string tail = (openStr != "") ? openStr : armStr;
   if(!hasOpen && inSession && !dailyBlocked && !orbPaused)
   {
      // Compute today's 15m ORB from M1 bars [nyOpenSrv .. orbEndSrv)
      MqlRates m1Orb[];
      int copied = CopyRates(sym, PERIOD_M1, nyOpenSrv, orbEndSrv - 1, m1Orb);
      if(copied >= InpOrbRangeMin - 2)
      {
         double orbH = -1e18, orbL = 1e18;
         for(int i = 0; i < copied; i++) { if(m1Orb[i].high > orbH) orbH = m1Orb[i].high; if(m1Orb[i].low < orbL) orbL = m1Orb[i].low; }
         // Last closed H1 bar at or before orbEndSrv (e.g. 08:00-09:00 NY at 09:45 NY)
         int h1Shift = iBarShift(sym, PERIOD_H1, orbEndSrv - 3600, false);
         // Ensure closed H1 bar (at or before orbEndSrv)
         MqlRates h1r[]; double h1e[];
         int h1Trend = 0;
         if(h1Shift >= 1 && CopyRates(sym, PERIOD_H1, h1Shift, 1, h1r) == 1 && CopyBuffer(orbHtfEmaHandle, 0, h1Shift, 1, h1e) == 1)
            h1Trend = (h1r[0].close > h1e[0]) ? 1 : ((h1r[0].close < h1e[0]) ? -1 : 0);
         if(tail == "") tail = (h1Trend > 0) ? "UP" : ((h1Trend < 0) ? "DN" : "WT");

         MqlRates m15[];
         if(orbH > orbL && h1Trend != 0 && CopyRates(sym, PERIOD_M15, 1, 1, m15) == 1)
         {
            if(m15[0].time >= orbEndSrv && m15[0].time != orbLastBar)
            {
               orbLastBar = m15[0].time;
               int side = (m15[0].close > orbH) ? 1 : ((m15[0].close < orbL) ? -1 : 0);
               if(side != 0 && side == h1Trend)
               {
                  bool buy = (side > 0);
                  double entry = buy ? NormalizeDouble(m15[0].high + InpOrbSpreadPts, digits) : NormalizeDouble(m15[0].low, digits);
                  double sl    = buy ? NormalizeDouble(orbL, digits) : NormalizeDouble(orbH + InpOrbSpreadPts, digits);
                  double rpu   = buy ? (entry - sl) : (sl - entry);
                  double minRiskPts = MathMax(InpOrbSpreadPts * 2.0, entry * 0.0003);
                  if(rpu >= minRiskPts)
                  {
                     double tp = buy ? NormalizeDouble(entry + rpu * InpOrbRewardRisk, digits) : NormalizeDouble(entry - rpu * InpOrbRewardRisk, digits);
                     double lots = EaLotsForRiskCustom(buy ? ORDER_TYPE_BUY : ORDER_TYPE_SELL, sym, entry, sl, orbLiveRisk);
                     if(lots > 0.0)
                     {
                        CancelOrbOrders(sym);
                        bool ok = buy
                           ? orbTrade.BuyStop(lots, entry, sym, sl, tp, ORDER_TIME_GTC, 0, "ORB15-EA-BUY")
                           : orbTrade.SellStop(lots, entry, sym, sl, tp, ORDER_TIME_GTC, 0, "ORB15-EA-SELL");
                        if(ok)
                        {
                           orbExpTime = MathMin(sessEndSrv, m15[0].time + InpOrbSigTfMin * 60 * (InpOrbExpiryBars + 1));
                           tail = StringFormat("ARMED %s@%s", (buy ? "B" : "S"), DoubleToString(entry, digits));
                           Alert("BTC Lab ORB15: ", (buy ? "BUY_STOP " : "SELL_STOP "), DoubleToString(lots, 2), " ", sym,
                                 " @ ", DoubleToString(entry, digits), " SL ", DoubleToString(sl, digits), " TP ", DoubleToString(tp, digits));
                        }
                     }
                  }
               }
            }
         }
      }
   }
   string st = stoppedToday ? "STOP_DAY" : (manualPause ? "PAUSED" : (!orbLiveOn ? "OFF" : (isWeekend ? "WKND" : (!inSession ? "WAIT_NY" : (dailyBlocked ? "CAP" : "ACTIVE")))));
   if(tail == "") tail = "WT";
   orbStatusText = StringFormat("%-6s | %d/%d W%d | R$%.1f | %s", st, entriesToday, InpOrbDailyMax, winsToday, orbLiveRisk, tail);
   orbStateHud = st;
   orbRiskHud = orbLiveRisk;
   orbEntriesHud = entriesToday;
   orbWinsHud = winsToday;
   orbLossesHud = lossesToday;
   orbOpenHud = openToday;
   orbRealizedHud = realizedNet;
   orbFloatHud = orbFloatPnl;
   MqlDateTime nyIstDt; TimeToStruct(nyOpenGmt + 19800, nyIstDt);
   if(openStr != "") orbWaitHud = openStr;
   else if(armStr != "") orbWaitHud = armStr;
   else if(stoppedToday) orbWaitHud = "Paused Today";
   else if(manualPause) orbWaitHud = "Manual Pause";
   else if(!orbLiveOn) orbWaitHud = "Disabled";
   else if(isWeekend) orbWaitHud = "Monday NY Open";
   else if(!inSession) orbWaitHud = StringFormat("NY 09:30 (%02d:%02d IST)", nyIstDt.hour, nyIstDt.min);
   else if(dailyBlocked) orbWaitHud = (InpOrbStopAfterWin && winsToday > 0) ? "1W Cap Done" : "Daily Cap Done";
   else orbWaitHud = "15m Brk+H1 EMA20";
}

int OnInit()
{
   eaTrade.SetExpertMagicNumber(InpEaMagic);
   liqTrade.SetExpertMagicNumber(InpLiqMagic);
   orbTrade.SetExpertMagicNumber(InpOrbMagic);
   Print("BtcLabMt5Bridge v3 INIT: EMA5=", InpFiveEmaEaEnabled, " R$", InpEaRiskUsd,
         " | LIQ60=", InpLiqSweepEaEnabled, " R$", InpLiqRiskUsd,
         " | ORB15=", InpOrbEaEnabled, " R$", InpOrbRiskUsd);
   EventSetMillisecondTimer(InpTimerMs);
   RunLiqSweep60mEa();
   RunNyOrb15mEa();
   RunFiveEmaEa();
   WriteStateJson();
   WriteFundingPipsM1Snapshots();
   WriteFundingPipsM1HistoryBackfill(true);
   return(INIT_SUCCEEDED);
}

void OnDeinit(const int reason)
{
   EventKillTimer();
   DeleteChartHud();
}

void OnTimer()
{
   RunLiqSweep60mEa();
   RunNyOrb15mEa();
   RunFiveEmaEa();
   ProcessCommandIfPresent();
   WriteStateJson();
   WriteFundingPipsM1Snapshots();
   WriteFundingPipsM1HistoryBackfill(false);
}

void OnTick()
{
   RunLiqSweep60mEa();
   RunNyOrb15mEa();
   RunFiveEmaEa();
   WriteStateJson();
}
//+------------------------------------------------------------------+
