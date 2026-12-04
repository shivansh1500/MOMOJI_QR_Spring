package com.momoji.backend.config;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CloudinaryConfig {

    private static final Logger log = LoggerFactory.getLogger(CloudinaryConfig.class);

    @Bean
    public Cloudinary cloudinary(AppProperties appProperties) {
        AppProperties.CloudinaryProps props = appProperties.getCloudinary();
        if (isConfigured(props.getCloudName()) && isConfigured(props.getApiKey()) && isConfigured(props.getApiSecret())) {
            log.info("Cloudinary configured successfully.");
            return new Cloudinary(ObjectUtils.asMap(
                    "cloud_name", props.getCloudName(),
                    "api_key", props.getApiKey(),
                    "api_secret", props.getApiSecret(),
                    "secure", true
            ));
        }
        log.warn("Cloudinary credentials missing. File uploads will fall back to mock links.");
        return new Cloudinary();
    }

    private boolean isConfigured(String val) {
        return val != null && !val.isBlank() && !val.startsWith("your_cloudinary_");
    }
}
