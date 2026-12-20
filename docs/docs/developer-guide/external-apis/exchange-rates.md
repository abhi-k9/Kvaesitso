# Currency exchange rates

`ExchangeRateWorker` fetches the [European Central Bank daily XML feed](https://www.ecb.europa.eu/stats/eurofxref/eurofxref-daily.xml)
without credentials. A rate is the value of one euro in the listed currency.

The worker validates a single dated snapshot before writing to Room. It rejects oversized
feeds, document type declarations, duplicate codes, invalid dates and nonpositive or
nonfinite rates. On failure it keeps the previous rates and asks WorkManager to retry.
Run `./gradlew :data:currencies:testDebugUnitTest` to check the parser without a network.
