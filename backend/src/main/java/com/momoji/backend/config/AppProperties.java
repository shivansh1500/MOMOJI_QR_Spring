package com.momoji.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private int port = 5001;
    private Jwt jwt = new Jwt();
    private String cookieDomain = "localhost";
    private String clientOrigin = "http://localhost:5173";
    private String nodeEnv = "development";
    private CloudinaryProps cloudinary = new CloudinaryProps();
    private SocketIo socketIo = new SocketIo();

    public static class Jwt {
        private String secret = "momoji_secret_jwt_token_key_change_this_for_production";
        private String expiresIn = "8h";

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }

        public String getExpiresIn() {
            return expiresIn;
        }

        public void setExpiresIn(String expiresIn) {
            this.expiresIn = expiresIn;
        }
    }

    public static class CloudinaryProps {
        private String cloudName = "";
        private String apiKey = "";
        private String apiSecret = "";

        public String getCloudName() {
            return cloudName;
        }

        public void setCloudName(String cloudName) {
            this.cloudName = cloudName;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getApiSecret() {
            return apiSecret;
        }

        public void setApiSecret(String apiSecret) {
            this.apiSecret = apiSecret;
        }
    }

    public static class SocketIo {
        private int port = 15001;

        public int getPort() {
            return port;
        }

        public void setPort(int port) {
            this.port = port;
        }
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public Jwt getJwt() {
        return jwt;
    }

    public void setJwt(Jwt jwt) {
        this.jwt = jwt;
    }

    public String getCookieDomain() {
        return cookieDomain;
    }

    public void setCookieDomain(String cookieDomain) {
        this.cookieDomain = cookieDomain;
    }

    public String getClientOrigin() {
        return clientOrigin;
    }

    public void setClientOrigin(String clientOrigin) {
        this.clientOrigin = clientOrigin;
    }

    public String getNodeEnv() {
        return nodeEnv;
    }

    public void setNodeEnv(String nodeEnv) {
        this.nodeEnv = nodeEnv;
    }

    public CloudinaryProps getCloudinary() {
        return cloudinary;
    }

    public void setCloudinary(CloudinaryProps cloudinary) {
        this.cloudinary = cloudinary;
    }

    public SocketIo getSocketio() {
        return socketIo;
    }

    public void setSocketio(SocketIo socketIo) {
        this.socketIo = socketIo;
    }

    public boolean isProduction() {
        return "production".equalsIgnoreCase(nodeEnv);
    }
}
