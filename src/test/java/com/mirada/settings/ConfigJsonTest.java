package com.mirada.settings;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The JSON of the config files, read and written by Jackson as plain classes (PLAT-14). */
class ConfigJsonTest {

    @Test
    void aFlatFileIsItsVersionThenItsKeysSorted() {
        Properties values = new Properties();
        values.setProperty("theme", "dark");
        values.setProperty("slideshow.seconds", "7");
        values.setProperty("start.info", "true");
        values.setProperty("zoom.scale", "2.5");
        values.setProperty("palette.keys", "C-S-p f1");
        values.setProperty(Migrations.VERSION_KEY, "1"); // the schema's version is the one written
        String json = text(ConfigJson.encode(values, ConfigJson.Shape.FLAT, 5));
        assertEquals("""
                {
                  "schemaVersion" : 5,
                  "palette.keys" : "C-S-p f1",
                  "slideshow.seconds" : 7,
                  "start.info" : true,
                  "theme" : "dark",
                  "zoom.scale" : 2.5
                }
                """, json.replace("\r\n", "\n"));
    }

    @Test
    void everyValueReadsBackAsTheTextItWas() throws IOException {
        Properties values = new Properties();
        for (String value : new String[] {
            "true",
            "false",
            "TRUE",
            "7",
            "-7",
            "0",
            "-0",
            "007",
            "+3",
            "2.5",
            "2.50",
            "1.0E-4",
            "",
            " spaced ",
            "a\"quote\\",
            "99999999999999999999",
            "Ünïcødé"
        }) values.setProperty("k" + values.size(), value);
        Properties back = ConfigJson.decode(ConfigJson.encode(values, ConfigJson.Shape.FLAT, 5), ConfigJson.Shape.FLAT);
        assertEquals("5", back.remove(Migrations.VERSION_KEY));
        assertEquals(values, back);
    }

    @Test
    void aValueThatIsNotOneOfOursIsDroppedAndAnUnknownFieldIgnored() throws IOException {
        Properties read = ConfigJson.decode(
                bytes(
                        "{\"schemaVersion\": 3, \"theme\": \"dark\", \"later\": {\"a\": 1}, \"list\": [1], \"gone\": null}"),
                ConfigJson.Shape.FLAT);
        assertEquals("dark", read.getProperty("theme"));
        assertEquals("3", read.getProperty(Migrations.VERSION_KEY));
        assertNull(read.getProperty("later"));
        assertNull(read.getProperty("list"));
        assertNull(read.getProperty("gone"));
        Properties unversioned = ConfigJson.decode(bytes("{\"theme\": \"dark\"}"), ConfigJson.Shape.FLAT);
        assertNull(unversioned.getProperty(Migrations.VERSION_KEY));
    }

    @Test
    void marksAreAListInOrderWithFalsesLeftOut() throws IOException {
        Properties values = new Properties();
        values.setProperty("mark.4.path", "/b");
        values.setProperty("mark.4.folder", "true");
        values.setProperty("mark.4.note", "Holiday");
        values.setProperty("mark.1.path", "/a.jpg");
        values.setProperty("mark.1.bookmark", "true");
        String json = text(ConfigJson.encode(values, ConfigJson.Shape.MARKS, 3));
        assertTrue(json.startsWith("{\n  \"schemaVersion\" : 3,\n  \"marks\" : [ {"), json);
        assertTrue(json.indexOf("a.jpg") < json.indexOf("\"note\" : \"Holiday\""), "numbered order: " + json);
        assertFalse(json.contains("false"), json);
        assertFalse(json.contains("\"note\" : \"\""), json);

        Properties back = ConfigJson.decode(json.getBytes(StandardCharsets.UTF_8), ConfigJson.Shape.MARKS);
        assertEquals("true", back.getProperty("mark.0.bookmark"));
        assertEquals("Holiday", back.getProperty("mark.1.note"));
        assertEquals("true", back.getProperty("mark.1.folder"));
        assertEquals(2, Bookmarks.marksOf(back).size());
    }

    @Test
    void anythingButAnObjectOfTheShapeIsRefused() {
        for (String text :
                new String[] {"", "null", "[]", "3", "{\"a\": 1} x", "{\"marks\": {}}", "{\"marks\": [3]}"}) {
            assertThrows(IOException.class, () -> ConfigJson.decode(bytes(text), ConfigJson.Shape.MARKS), text);
        }
        assertThrows(IOException.class, () -> ConfigJson.decode(bytes("{\"a\": 1,}"), ConfigJson.Shape.FLAT));
    }

    @Test
    void aNumberIsWrittenAsOneOnlyWhenItReadsBackTheSame() {
        assertEquals(7L, ConfigJson.typed("7"));
        assertEquals("007", ConfigJson.typed("007"));
        assertEquals("-0", ConfigJson.typed("-0"));
        assertEquals("+3", ConfigJson.typed("+3"));
        assertEquals(2.5, ConfigJson.typed("2.5"));
        assertEquals("2.50", ConfigJson.typed("2.50"));
        assertEquals("1.0E-4", ConfigJson.typed("1.0E-4"));
        assertEquals(true, ConfigJson.typed("true"));
        assertEquals("True", ConfigJson.typed("True"));
        assertEquals("99999999999999999999", ConfigJson.typed("99999999999999999999"));
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static String text(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
