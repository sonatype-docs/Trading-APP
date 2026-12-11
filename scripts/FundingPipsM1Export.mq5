#property copyright "BTC Lab"
#property version   "1.00"
#property script_show_inputs

// Read-only, separate-terminal export of the connected FundingPips server's M1 bars.
// MT5 bar timestamps are preserved as raw server-clock values; no UTC offset is assumed.
datetime MonthAfter(datetime value)
{
   MqlDateTime parts;
   TimeToStruct(value, parts);
   parts.day = 1;
   parts.hour = 0;
   parts.min = 0;
   parts.sec = 0;
   parts.mon++;
   if(parts.mon > 12)
   {
      parts.mon = 1;
      parts.year++;
   }
   return StructToTime(parts);
}

void OnStart()
{
   string server = AccountInfoString(ACCOUNT_SERVER);
   int status = FileOpen("fundingpips_m1_export_status.csv", FILE_WRITE | FILE_CSV | FILE_ANSI, ',');
   if(status == INVALID_HANDLE)
   {
      Print("M1 export: status file failed: ", GetLastError());
      return;
   }
   FileWrite(status, "server", "symbol", "range_start_server", "range_end_server", "bars", "first_bar_server", "last_bar_server", "synchronized", "error", "status");
   FileFlush(status);
   if(server != "FundingPips-SIM1")
   {
      FileWrite(status, server, "", "", "", 0, "", "", 0, 0, "WRONG_SERVER");
      FileClose(status);
      return;
   }

   string names[] = {"BTCUSD", "XAUUSD", "XAGUSD", "NDX100", "SPX500"};
   datetime requested_start = D'2021.12.10 00:00:00';
   for(int s = 0; s < ArraySize(names); s++)
   {
      string symbol = names[s];
      if(!SymbolSelect(symbol, true))
      {
         FileWrite(status, server, symbol, "", "", 0, "", "", 0, GetLastError(), "SYMBOL_SELECT_FAILED");
         FileFlush(status);
         continue;
      }
      // Use the symbol's live broker-clock bar, not TimeTradeServer(). In some
      // Wine terminal setups that clock can lag the broker's bar clock by hours.
      MqlRates latest[];
      int latest_copied = -1;
      bool latest_synchronized = false;
      for(int attempt = 0; attempt < 30; attempt++)
      {
         ResetLastError();
         latest_copied = CopyRates(symbol, PERIOD_M1, 0, 1, latest);
         latest_synchronized = SeriesInfoInteger(symbol, PERIOD_M1, SERIES_SYNCHRONIZED) != 0;
         if(latest_copied == 1 && latest_synchronized)
            break;
         Sleep(2000);
      }
      if(latest_copied != 1 || !latest_synchronized)
      {
         FileWrite(status, server, symbol, "", "", 0, "", "", 0, GetLastError(), "LATEST_BAR_FAILED");
         FileFlush(status);
         continue;
      }
      datetime last_complete = latest[0].time - 60;
      int digits = (int)SymbolInfoInteger(symbol, SYMBOL_DIGITS);
      string filename = "fundingpips_m1_" + symbol + ".csv";
      int output = FileOpen(filename, FILE_WRITE | FILE_CSV | FILE_ANSI, ',');
      if(output == INVALID_HANDLE)
      {
         FileWrite(status, server, symbol, "", "", 0, "", "", 0, GetLastError(), "OUTPUT_OPEN_FAILED");
         FileFlush(status);
         continue;
      }
      FileWrite(output, "server_time_raw", "server_time_text", "open", "high", "low", "close", "tick_volume", "spread_points", "real_volume");
      FileFlush(output);

      datetime cursor = requested_start;
      bool failed = false;
      while(cursor <= last_complete)
      {
         datetime next_month = MonthAfter(cursor);
         datetime through = (datetime)MathMin((long)(next_month - 60), (long)last_complete);
         MqlRates rates[];
         int copied = -1;
         int error = 0;
         bool synchronized = false;
         bool edges = false;
         for(int attempt = 0; attempt < 30; attempt++)
         {
            ArrayFree(rates);
            ResetLastError();
            copied = CopyRates(symbol, PERIOD_M1, cursor, through, rates);
            error = GetLastError();
            synchronized = SeriesInfoInteger(symbol, PERIOD_M1, SERIES_SYNCHRONIZED) != 0;
            if(copied > 0)
            {
               // Closed sessions can delay the first/last bar, but never a whole week.
               edges = rates[0].time <= cursor + 6 * 86400 &&
                       rates[copied - 1].time >= through - 6 * 86400;
               if(synchronized && edges) break;
            }
            Sleep(2000);
         }
         if(copied <= 0 || !synchronized || !edges)
         {
            FileWrite(status, server, symbol, TimeToString(cursor, TIME_DATE | TIME_MINUTES),
                      TimeToString(through, TIME_DATE | TIME_MINUTES), copied,
                      copied > 0 ? TimeToString(rates[0].time, TIME_DATE | TIME_MINUTES) : "",
                      copied > 0 ? TimeToString(rates[copied - 1].time, TIME_DATE | TIME_MINUTES) : "",
                      synchronized ? 1 : 0, error, "FETCH_INCOMPLETE");
            FileFlush(status);
            failed = true;
            break;
         }
         for(int i = 0; i < copied; i++)
         {
            MqlRates bar = rates[i];
            FileWrite(output, (long)bar.time, TimeToString(bar.time, TIME_DATE | TIME_MINUTES),
                      DoubleToString(bar.open, digits), DoubleToString(bar.high, digits),
                      DoubleToString(bar.low, digits), DoubleToString(bar.close, digits),
                      bar.tick_volume, bar.spread, bar.real_volume);
         }
         FileFlush(output);
         FileWrite(status, server, symbol, TimeToString(cursor, TIME_DATE | TIME_MINUTES),
                   TimeToString(through, TIME_DATE | TIME_MINUTES), copied,
                   TimeToString(rates[0].time, TIME_DATE | TIME_MINUTES),
                   TimeToString(rates[copied - 1].time, TIME_DATE | TIME_MINUTES),
                   synchronized ? 1 : 0, error, "OK");
         FileFlush(status);
         ArrayFree(rates);
         cursor = next_month;
      }
      FileClose(output);
      Print("M1 export ", symbol, failed ? " incomplete" : " complete");
   }
   FileClose(status);
}
