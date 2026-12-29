package com.localvault.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class TagUtilsTest {

    @Test
    public void splitsHalfWidthComma() {
        assertEquals(Arrays.asList("alpha", "beta"), TagUtils.split("alpha,beta"));
    }

    @Test
    public void splitsFullWidthComma() {
        assertEquals(Arrays.asList("工作", "个人"), TagUtils.split("工作，个人"));
    }

    @Test
    public void splitsMixedSeparatorsAndTrims() {
        List<String> tags = TagUtils.split(" 工作 ,, 个人，重要\n临时\r\n");
        assertEquals(Arrays.asList("工作", "个人", "重要", "临时"), tags);
    }

    @Test
    public void ignoresBlankInput() {
        assertTrue(TagUtils.split("").isEmpty());
        assertTrue(TagUtils.split(" ，, \n").isEmpty());
    }
}
