package com.example.multichat.common;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class EmojiCatalog {
    private static final List<String> EMOJIS = Collections.unmodifiableList(
            Arrays.asList("smile", "heart", "wow", "sad", "angry")
    );

    private EmojiCatalog() {
    }

    public static List<String> list() {
        return EMOJIS;
    }

    public static boolean isAllowed(String name) {
        if (name == null) {
            return false;
        }
        return EMOJIS.contains(name.trim());
    }

    public static String fileName(String name) {
        return name + ".png";
    }
}
