package com.example.aquaventure.dto.portal;

import java.util.LinkedHashMap;
import java.util.Map;

/** Small ordered map used for the "summary" objects returned next to list endpoints. */
public final class Summary {

    private Summary() {
    }

    public static Map<String, Object> of(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }
}
