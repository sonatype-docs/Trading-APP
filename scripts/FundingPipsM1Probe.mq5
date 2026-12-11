#property copyright "BTC Lab"
#property version   "1.00"
#property script_show_inputs

// Read-only probe for the connected MT5 account's M1 history boundaries.
void OnStart()
{
   int handle = FileOpen("fundingpips_m1_probe.csv", FILE_WRITE | FILE_CSV | FILE_ANSI, ',');
   if(handle == INVALID_HANDLE)
   {
      Print("History probe: could not open output file: ", GetLastError());
      return;
   }
   FileWrite(handle, "server", "symbol", "exists", "server_first", "terminal_first", "bars_cached", "last_bar", "error");
   string names[] = {"BTCUSD", "XAUUSD", "XAGUSD", "NAS100", "NDX100", "US500", "SPX500"};
   string server = AccountInfoString(ACCOUNT_SERVER);
   for(int i = 0; i < ArraySize(names); i++)
   {
      string sym = names[i];
      bool is_custom = false;
      bool exists = SymbolExist(sym, is_custom);
      ResetLastError();
      long first_server = SeriesInfoInteger(sym, PERIOD_M1, SERIES_SERVER_FIRSTDATE);
      long first_local = SeriesInfoInteger(sym, PERIOD_M1, SERIES_TERMINAL_FIRSTDATE);
      long bars = SeriesInfoInteger(sym, PERIOD_M1, SERIES_BARS_COUNT);
      long last_bar = SeriesInfoInteger(sym, PERIOD_M1, SERIES_LASTBAR_DATE);
      int error = GetLastError();
      FileWrite(handle, server, sym, exists ? 1 : 0, first_server, first_local, bars, last_bar, error);
   }
   FileClose(handle);
   Print("History probe finished for ", server);
}
