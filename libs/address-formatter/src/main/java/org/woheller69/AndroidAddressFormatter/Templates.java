package org.woheller69.AndroidAddressFormatter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;

enum Templates {
  WORLDWIDE("worldwide.json"),
  COUNTRY_NAMES("countrynames.json"),
  ALIASES("aliases.json"),
  ABBREVIATIONS("abbreviations.json"),
  COUNTRY_2_LANG("country2lang.json"),
  COUNTY_CODES("countycodes.json"),
  STATE_CODES("statecodes.json");

  private static final class Parser {
    static final ObjectMapper json = new ObjectMapper();
  }

  private final JsonNode data;

  Templates(String fileName) {
    // The enum is initialized once. Close each packaged stream before loading the next.
    try (InputStream input = Templates.class.getResourceAsStream("/" + fileName)) {
      if (input == null) throw new IllegalStateException("Missing address template " + fileName);
      data = Parser.json.readTree(input);
    } catch (IOException e) {
      throw new IllegalStateException("Invalid address template " + fileName, e);
    }
  }

  public JsonNode getData() {
    return data;
  }
}
