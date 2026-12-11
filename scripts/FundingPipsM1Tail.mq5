#property copyright "BTC Lab"
#property version   "1.00"
#property script_show_inputs

// Appends the completed server-clock tail after a long historical export.
void OnStart()
{
   string server = AccountInfoString(ACCOUNT_SERVER);
   if(server != "FundingPips-SIM1") return;
   int status = FileOpen("fundingpips_m1_tail_status.csv", FILE_WRITE | FILE_CSV | FILE_ANSI, ',');
   if(status == INVALID_HANDLE) return;
   FileWrite(status, "server", "symbol", "from_server", "through_server", "bars", "first_server", "last_server", "error", "status");
   string names[] = {"BTCUSD", "XAUUSD", "XAGUSD", "NDX100", "SPX500"};
   datetime from = D'2026.12.10 14:25:00';
   for(int s = 0; s < ArraySize(names); s++)
   {
      string symbol = names[s];
      SymbolSelect(symbol, true);
      datetime last_bar = (datetime)SeriesInfoInteger(symbol, PERIOD_M1, SERIES_LASTBAR_DATE);
      datetime through = last_bar - 60;
      if(through < from)
      {
         FileWrite(status, server, symbol, TimeToString(from, TIME_DATE | TIME_MINUTES),
                   TimeToString(through, TIME_DATE | TIME_MINUTES), 0, "", "", 0, "NO_NEW_BARS");
         continue;
      }
      MqlRates rates[];
      ResetLastError();
      int copied = CopyRates(symbol, PERIOD_M1, from, through, rates);
      int error = GetLastError();
      if(copied <= 0)
      {
         FileWrite(status, server, symbol, TimeToString(from, TIME_DATE | TIME_MINUTES),
                   TimeToString(through, TIME_DATE | TIME_MINUTES), copied, "", "", error, "FETCH_FAILED");
         continue;
      }
      string filename = "fundingpips_m1_" + symbol + ".csv";
      int output = FileOpen(filename, FILE_READ | FILE_WRITE | FILE_CSV | FILE_ANSI, ',');
      if(output == INVALID_HANDLE)
      {
         FileWrite(status, server, symbol, TimeToString(from, TIME_DATE | TIME_MINUTES),
                   TimeToString(through, TIME_DATE | TIME_MINUTES), copied, "", "", GetLastError(), "OUTPUT_OPEN_FAILED");
         continue;
      }
      FileSeek(output, 0, SEEK_END);
      int digits = (int)SymbolInfoInteger(symbol, SYMBOL_DIGITS);
      for(int i = 0; i < copied; i++)
      {
         MqlRates bar = rates[i];
         FileWrite(output, (long)bar.time, TimeToString(bar.time, TIME_DATE | TIME_MINUTES),
                   DoubleToString(bar.open, digits), DoubleToString(bar.high, digits),
                   DoubleToString(bar.low, digits), DoubleToString(bar.close, digits),
                   bar.tick_volume, bar.spread, bar.real_volume);
      }
      FileFlush(output);
      FileClose(output);
      FileWrite(status, server, symbol, TimeToString(from, TIME_DATE | TIME_MINUTES),
                TimeToString(through, TIME_DATE | TIME_MINUTES), copied,
                TimeToString(rates[0].time, TIME_DATE | TIME_MINUTES),
                TimeToString(rates[copied - 1].time, TIME_DATE | TIME_MINUTES), error, "OK");
      FileFlush(status);
   }
   FileClose(status);
}
