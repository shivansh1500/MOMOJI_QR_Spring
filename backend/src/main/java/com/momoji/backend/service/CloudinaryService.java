package com.momoji.backend.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class CloudinaryService {

    private static final Logger log = LoggerFactory.getLogger(CloudinaryService.class);

    private final Cloudinary cloudinary;

    public CloudinaryService(Cloudinary cloudinary) {
        this.cloudinary = cloudinary;
    }

    public String uploadImageToCloudinary(String imageStr) {
        if (imageStr == null || imageStr.isEmpty()) {
            return "";
        }
        if (imageStr.startsWith("http")) {
            return imageStr;
        }

        try {
            String cloudName = cloudinary.config.cloudName;
            if (cloudName != null && !cloudName.isBlank() && !cloudName.startsWith("your_cloudinary_")) {
                @SuppressWarnings("unchecked")
                Map<String, Object> result = cloudinary.uploader().upload(
                        imageStr,
                        ObjectUtils.asMap("folder", "momoji")
                );
                Object secureUrl = result.get("secure_url");
                if (secureUrl != null) {
                    return secureUrl.toString();
                }
            }
        } catch (Exception err) {
            log.error("Cloudinary upload error:", err);
        }
        return "/placeholder.jpg";
    }
}
