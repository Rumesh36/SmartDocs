package com.smartdocs.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.upload")
public class UploadProperties {

    private long maxFileSizeBytes = 10L * 1024L * 1024L;
    private int minSelectablePdfTextLength = 20;

    public long getMaxFileSizeBytes() {
        return maxFileSizeBytes;
    }

    public void setMaxFileSizeBytes(long maxFileSizeBytes) {
        this.maxFileSizeBytes = maxFileSizeBytes;
    }

    public int getMinSelectablePdfTextLength() {
        return minSelectablePdfTextLength;
    }

    public void setMinSelectablePdfTextLength(int minSelectablePdfTextLength) {
        this.minSelectablePdfTextLength = minSelectablePdfTextLength;
    }
}
