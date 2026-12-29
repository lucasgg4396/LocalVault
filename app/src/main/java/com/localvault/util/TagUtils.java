package com.localvault.util;

import java.util.ArrayList;
import java.util.List;

/** 标签文本解析：兼容半角逗号、全角逗号与换行。 */
public final class TagUtils {

    private TagUtils() {
    }

    public static List<String> split(String text) {
        List<String> tags = new ArrayList<>();
        if (text == null) {
            return tags;
        }
        for (String part : text.split("[,，\\n\\r]+")) {
            String tag = part.trim();
            if (!tag.isEmpty()) {
                tags.add(tag);
            }
        }
        return tags;
    }
}
