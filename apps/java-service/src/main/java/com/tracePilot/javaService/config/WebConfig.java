package com.tracePilot.javaService.config;


import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry){
        registry.addMapping("/api/**")
                // 本项目是本地验收环境：放行 localhost/127.0.0.1 的任意端口
                // （dev 5173、打包预览 4173、vite 自动换的 5174…），生产应锁死具体域名
                .allowedOriginPatterns("http://localhost:*", "http://127.0.0.1:*")
                .allowedHeaders("*")
                .allowedMethods("POST","GET","PUT","DELETE" ,"OPTIONS")
                .allowCredentials(true)
        ;
    }
}


