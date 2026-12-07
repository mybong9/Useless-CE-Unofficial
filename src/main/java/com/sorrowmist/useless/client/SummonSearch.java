package com.sorrowmist.useless.client;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;

final class SummonSearch {
    private SummonSearch() {}

    private static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKC).trim().toLowerCase(Locale.ROOT);
    }

    static final class Query {
        final String text;
        private final String pinyin;

        Query(String text) {
            this.text = normalize(text);
            String latin = Normalizer.normalize(this.text, Normalizer.Form.NFD).replace("u\u0308", "v");
            this.pinyin = this.text.codePoints().anyMatch(point -> Character.UnicodeScript.of(point) == Character.UnicodeScript.HAN)
                    ? "" : latin.replaceAll("[^a-z0-9]", "");
        }

        boolean matches(String id, Name name) {
            return name.plain.contains(text) || id.contains(text) || id.replace('_', ' ').contains(text)
                    || !pinyin.isEmpty() && name.matchesPinyin(pinyin);
        }
    }

    static final class Name {
        private final String plain;
        private String full, initials;

        Name(String displayName) {
            plain = normalize(displayName.replaceAll("(?i)§[0-9a-fk-or]", ""));
        }

        boolean matchesPinyin(String query) {
            if (full == null) romanize();
            return full.contains(query) || initials.contains(query);
        }

        private void romanize() {
            StringBuilder pinyin = new StringBuilder();
            StringBuilder first = new StringBuilder();
            boolean wordStart = true;
            for (int offset = 0; offset < plain.length();) {
                int point = plain.codePointAt(offset);
                offset += Character.charCount(point);
                if (Character.UnicodeScript.of(point) == Character.UnicodeScript.HAN) {
                    String reading = Dictionary.INSTANCE.reading(point);
                    if (reading != null) {
                        pinyin.append(reading);
                        first.append(reading.charAt(0));
                    }
                    wordStart = true;
                } else if (Character.isLetterOrDigit(point)) {
                    pinyin.appendCodePoint(point);
                    if (wordStart) first.appendCodePoint(point);
                    wordStart = false;
                } else {
                    wordStart = true;
                }
            }
            full = pinyin.toString();
            initials = first.toString();
        }
    }

    private static final class Dictionary {
        static final Dictionary INSTANCE = load();
        private final String[] syllables;
        private final int[] points;
        private final short[] readings;

        private Dictionary(String[] syllables, int[] points, short[] readings) {
            this.syllables = syllables;
            this.points = points;
            this.readings = readings;
        }

        String reading(int point) {
            int index = Arrays.binarySearch(points, point);
            return index >= 0 ? syllables[readings[index]] : null;
        }

        private static Dictionary load() {
            try (DataInputStream input = new DataInputStream(new BufferedInputStream(
                    SummonSearch.class.getResourceAsStream("/assets/useless_mod/pinyin.bin")))) {
                String[] syllables = new String[Integer.reverseBytes(input.readInt())];
                for (int i = 0; i < syllables.length; i++) {
                    byte[] letters = new byte[input.readUnsignedByte()];
                    input.readFully(letters);
                    syllables[i] = new String(letters, StandardCharsets.US_ASCII);
                }
                int[] points = new int[Integer.reverseBytes(input.readInt())];
                short[] readings = new short[points.length];
                for (int i = 0; i < points.length; i++) {
                    points[i] = Integer.reverseBytes(input.readInt());
                    readings[i] = Short.reverseBytes(input.readShort());
                }
                return new Dictionary(syllables, points, readings);
            } catch (IOException failure) {
                throw new IllegalStateException("Cannot load the staff pinyin dictionary", failure);
            }
        }
    }
}
