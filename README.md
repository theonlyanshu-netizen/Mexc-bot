# MEXC Desk Bot (Compose Desktop)

A native macOS desktop app scaffold for viewing MEXC candles, basic indicators (RSI, SMA20),
and a tiny "AI-lite" scoring. Starts in **Paper Mode**. Live orders are stubbed for safety.

## Run (IntelliJ)
1. Open the project folder in **IntelliJ IDEA** (Community is fine).
2. Let Gradle sync. (It will download Compose + Ktor.)
3. Run the `main()` in `Main.kt`.

## Run (CLI)
- You can also run from terminal after IntelliJ sets up Gradle:
  ```bash
  ./gradlew :run
  ```

## Live trading (optional, advanced)
- Set environment variables before running:
  ```bash
  export MEXC_API_KEY="your_api_key"
  export MEXC_API_SECRET="your_api_secret"
  ./gradlew :run
  ```
- The demo order call is commented out in `AiLite.kt`. Uncomment only after testing.
- Use sub-accounts and IP whitelists. Start tiny.

## Notes
- Chart is minimalist to keep the starter small. We can swap in a proper candlestick Canvas later.
- Not financial advice. For education/testing only.
