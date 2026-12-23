#property copyright "BTC Lab"
#property version   "1.00"
#property strict
// Read-only account exporter for multi-account monitoring.
// Contains NO trading or order modification logic.

input string InpAccountSlot = "10k"; // Output slot name (e.g. 10k, 100k_1, 100k_2)
input int    InpIntervalMs  = 1000;  // Export interval (ms)

string EscapeJson(string s)
{
   StringReplace(s, "\\", "\\\\");
   StringReplace(s, "\"", "\\\"");
   StringReplace(s, "\r", " ");
   StringReplace(s, "\n", " ");
   return s;
}

double CalcTodayIstRealizedNet()
{
   datetime gmtNow = TimeGMT();
   datetime istDayStartGmt = ((gmtNow + 19800) / 86400) * 86400 - 19800;
   int offsetSec = (int)(TimeCurrent() - TimeGMT());
   datetime dayStartServer = istDayStartGmt + offsetSec;
   double net = 0.0;
   if(HistorySelect(dayStartServer, TimeCurrent() + 3600))
   {
      int total = HistoryDealsTotal();
      for(int i = 0; i < total; i++)
      {
         ulong tk = HistoryDealGetTicket(i);
         if(tk == 0) continue;
         long entry = HistoryDealGetInteger(tk, DEAL_ENTRY);
         if(entry == DEAL_ENTRY_IN || entry == DEAL_ENTRY_OUT || entry == DEAL_ENTRY_INOUT)
         {
            net += HistoryDealGetDouble(tk, DEAL_PROFIT)
                 + HistoryDealGetDouble(tk, DEAL_COMMISSION)
                 + HistoryDealGetDouble(tk, DEAL_SWAP);
         }
      }
   }
   return net;
}

void ExportState()
{
   long   login    = AccountInfoInteger(ACCOUNT_LOGIN);
   string loginStr = IntegerToString(login);
   string fileName = "btc_lab_mt5_login_" + loginStr + ".json";
   string tmpName  = fileName + ".tmp";

   string broker   = EscapeJson(AccountInfoString(ACCOUNT_COMPANY));
   string server   = EscapeJson(AccountInfoString(ACCOUNT_SERVER));
   string name     = EscapeJson(AccountInfoString(ACCOUNT_NAME));
   string currency = EscapeJson(AccountInfoString(ACCOUNT_CURRENCY));
   long   leverage = AccountInfoInteger(ACCOUNT_LEVERAGE);
   double balance  = AccountInfoDouble(ACCOUNT_BALANCE);
   double equity   = AccountInfoDouble(ACCOUNT_EQUITY);
   double margin   = AccountInfoDouble(ACCOUNT_MARGIN);
   double freeM    = AccountInfoDouble(ACCOUNT_MARGIN_FREE);
   double todayNet = CalcTodayIstRealizedNet();
   long   nowMs    = (long)TimeGMT() * 1000L;

   string json = "{";
   json += "\"slot\":\"" + EscapeJson(InpAccountSlot) + "\",";
   json += "\"updatedAtGmt\":" + IntegerToString((long)TimeGMT()) + ",";
   json += "\"updatedAtMs\":" + IntegerToString(nowMs) + ",";
   json += "\"account\":{";
   json += "\"broker\":\"" + broker + "\",";
   json += "\"server\":\"" + server + "\",";
   json += "\"name\":\"" + name + "\",";
   json += "\"login\":\"" + IntegerToString(login) + "\",";
   json += "\"currency\":\"" + currency + "\",";
   json += "\"balance\":" + DoubleToString(balance, 2) + ",";
   json += "\"equity\":" + DoubleToString(equity, 2) + ",";
   json += "\"margin\":" + DoubleToString(margin, 2) + ",";
   json += "\"freeMargin\":" + DoubleToString(freeM, 2) + ",";
   json += "\"leverage\":" + IntegerToString(leverage) + ",";
   json += "\"todayRealizedNet\":" + DoubleToString(todayNet, 2);
   json += "},";

   // Open positions
   json += "\"positions\":[";
   int pAdded = 0;
   for(int i = 0; i < PositionsTotal(); i++)
   {
      ulong pt = PositionGetTicket(i);
      if(pt == 0) continue;
      string sym = EscapeJson(PositionGetString(POSITION_SYMBOL));
      int digits = (int)SymbolInfoInteger(PositionGetString(POSITION_SYMBOL), SYMBOL_DIGITS);
      if(digits <= 0) digits = 2;
      long ptype = PositionGetInteger(POSITION_TYPE);
      if(pAdded > 0) json += ",";
      json += "{";
      json += "\"id\":\"" + IntegerToString((long)pt) + "\",";
      json += "\"symbol\":\"" + sym + "\",";
      json += "\"side\":\"" + (ptype == POSITION_TYPE_BUY ? "BUY" : "SELL") + "\",";
      json += "\"volume\":" + DoubleToString(PositionGetDouble(POSITION_VOLUME), 2) + ",";
      json += "\"openPrice\":" + DoubleToString(PositionGetDouble(POSITION_PRICE_OPEN), digits) + ",";
      json += "\"currentPrice\":" + DoubleToString(PositionGetDouble(POSITION_PRICE_CURRENT), digits) + ",";
      json += "\"sl\":" + DoubleToString(PositionGetDouble(POSITION_SL), digits) + ",";
      json += "\"tp\":" + DoubleToString(PositionGetDouble(POSITION_TP), digits) + ",";
      json += "\"profit\":" + DoubleToString(PositionGetDouble(POSITION_PROFIT), 2) + ",";
      json += "\"swap\":" + DoubleToString(PositionGetDouble(POSITION_SWAP), 2);
      json += "}";
      pAdded++;
   }
   json += "],";

   // Pending orders
   json += "\"orders\":[";
   int oAdded = 0;
   for(int i = 0; i < OrdersTotal(); i++)
   {
      ulong tk = OrderGetTicket(i);
      if(tk == 0) continue;
      string sym = EscapeJson(OrderGetString(ORDER_SYMBOL));
      int digits = (int)SymbolInfoInteger(OrderGetString(ORDER_SYMBOL), SYMBOL_DIGITS);
      if(digits <= 0) digits = 2;
      long otype = OrderGetInteger(ORDER_TYPE);
      string sideStr = (otype == ORDER_TYPE_BUY_STOP || otype == ORDER_TYPE_BUY_LIMIT || otype == ORDER_TYPE_BUY) ? "BUY" : "SELL";
      if(oAdded > 0) json += ",";
      json += "{";
      json += "\"id\":\"" + IntegerToString((long)tk) + "\",";
      json += "\"symbol\":\"" + sym + "\",";
      json += "\"side\":\"" + sideStr + "\",";
      json += "\"type\":\"" + EscapeJson(EnumToString((ENUM_ORDER_TYPE)otype)) + "\",";
      json += "\"volume\":" + DoubleToString(OrderGetDouble(ORDER_VOLUME_CURRENT), 2) + ",";
      json += "\"price\":" + DoubleToString(OrderGetDouble(ORDER_PRICE_OPEN), digits) + ",";
      json += "\"sl\":" + DoubleToString(OrderGetDouble(ORDER_SL), digits) + ",";
      json += "\"tp\":" + DoubleToString(OrderGetDouble(ORDER_TP), digits);
      json += "}";
      oAdded++;
   }
   json += "]}";

   int h = FileOpen(tmpName, FILE_WRITE | FILE_TXT | FILE_ANSI | FILE_COMMON);
   if(h != INVALID_HANDLE)
   {
      FileWriteString(h, json);
      FileClose(h);
      FileMove(tmpName, FILE_COMMON, fileName, FILE_COMMON | FILE_REWRITE);
   }
}

int OnInit()
{
   EventSetMillisecondTimer(MathMax(500, InpIntervalMs));
   ExportState();
   return(INIT_SUCCEEDED);
}

void OnDeinit(const int reason)
{
   EventKillTimer();
}

void OnTimer()
{
   ExportState();
}

void OnTick()
{
   ExportState();
}
