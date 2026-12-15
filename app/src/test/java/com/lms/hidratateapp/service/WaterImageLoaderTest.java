package com.lms.hidratateapp.service;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WaterImageLoaderTest {
    @Test
    public void acceptsWikimediaThumbnailAndUploadHosts() {
        assertTrue(WaterImageLoader.isAllowedHost("thumb.wikimedia.org"));
        assertTrue(WaterImageLoader.isAllowedHost("upload.wikimedia.org"));
    }

    @Test
    public void rejectsOtherHostsAndSimilarNames() {
        assertFalse(WaterImageLoader.isAllowedHost("other.wikimedia.org"));
        assertFalse(WaterImageLoader.isAllowedHost("thumb.wikimedia.org.example.com"));
        assertFalse(WaterImageLoader.isAllowedHost("fakeupload.wikimedia.org"));
    }
}
