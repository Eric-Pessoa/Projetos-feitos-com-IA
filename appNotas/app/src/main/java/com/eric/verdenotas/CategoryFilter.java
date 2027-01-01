package com.eric.verdenotas;

import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;

final class CategoryFilter {
    static Set<String> parse(String categories) {
        Set<String> result = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (String part : categories.split(",")) {
            String category = part.trim();
            if (!category.isEmpty()) result.add(category);
        }
        return result;
    }

    static boolean matches(String categories, Collection<String> selected) {
        return parse(categories).containsAll(selected);
    }
}
