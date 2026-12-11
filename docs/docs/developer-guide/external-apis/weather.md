# Weather services

The fork ships a MET Norway contact resource, so the default provider works
without local credentials. Provider discovery reads optional resources by name.
The release resource shrinker keeps those names through
`data/weather/src/main/res/raw/keep_weather_config.xml`.

## OpenWeatherMap

To enable OpenWeatherMap in a local build, copy
`data/weather/src/main/res/values/config_example.xml` to a sibling file named
`config.xml`. Uncomment only `openweathermap_key` and supply your API key.
The provider requests current conditions and a forecast. [OpenWeatherMap](https://openweathermap.org/)

## Meteorologisk institutt[^1]

The MET Norway provider sends the package name, signing certificate hash and
contact information in its User-Agent. For a separately distributed fork, set
the contact in `data/weather/src/main/res/values/metno_contact.xml` to an email
address or website where its maintainer can be reached. [MET Norway terms](https://api.met.no/doc/TermsOfService)

## Bright Sky / Deutscher Wetterdienst[^1]

Bright Sky is an API that converts data published by the Deutscher Wetterdienst to an easier
to work with JSON format. The API is free to use and requires no additional configuration, however
it only provides weather data for locations in Germany.

---

[^1]:
    These weather providers do not provide any means of geocoding or location lookup. Instead, the
    Android Geocoder API is used to lookup locations (in fixed location mode) and location names (in
    auto location mode). While most devices ship a Geocoder as part of the Google Play service, some
    might not have a Geocoder installed. In these cases, this provider might not work properly (no
    support for fixed locations and lat/lon values will be displayed instead of location names).
