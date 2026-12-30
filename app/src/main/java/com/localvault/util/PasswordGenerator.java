package com.localvault.util;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 基于 SecureRandom 的密码生成器。 */
public final class PasswordGenerator {

    private static final String UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijklmnopqrstuvwxyz";
    private static final String DIGITS = "0123456789";
    /** 允许的符号：! @ # $ % ^ & * ( ) _ + = [ ] { } ; : , ? . */
    private static final String SYMBOLS = "!@#$%^&*()_+={}[];:,?.";

    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordGenerator() {
    }

    public static String generate(int length, boolean upper, boolean lower,
                                  boolean digits, boolean symbols) {
        StringBuilder alphabet = new StringBuilder();
        List<String> required = new ArrayList<>();
        if (upper) {
            alphabet.append(UPPER);
            required.add(UPPER);
        }
        if (lower) {
            alphabet.append(LOWER);
            required.add(LOWER);
        }
        if (digits) {
            alphabet.append(DIGITS);
            required.add(DIGITS);
        }
        if (symbols) {
            alphabet.append(SYMBOLS);
            required.add(SYMBOLS);
        }
        if (alphabet.length() == 0) {
            alphabet.append(LOWER);
            required.add(LOWER);
        }
        int size = Math.max(length, required.size());
        char[] out = new char[size];
        for (int i = 0; i < required.size(); i++) {
            String set = required.get(i);
            out[i] = set.charAt(RANDOM.nextInt(set.length()));
        }
        for (int i = required.size(); i < size; i++) {
            out[i] = alphabet.charAt(RANDOM.nextInt(alphabet.length()));
        }
        // Fisher-Yates 洗牌
        for (int i = size - 1; i > 0; i--) {
            int j = RANDOM.nextInt(i + 1);
            char tmp = out[i];
            out[i] = out[j];
            out[j] = tmp;
        }
        return new String(out);
    }

    /** 供单元测试使用。 */
    static List<Character> charsOf(String s) {
        List<Character> list = new ArrayList<>();
        for (char c : s.toCharArray()) {
            list.add(c);
        }
        Collections.sort(list);
        return list;
    }
}
