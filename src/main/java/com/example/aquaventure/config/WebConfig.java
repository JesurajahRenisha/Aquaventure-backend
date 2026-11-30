package com.example.aquaventure.config;

import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Serves uploaded images (lesson, instructor, equipment, location, school, avatar) from the storage directory. */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final String baseDir;

    public WebConfig(@Value("${app.storage.local.base-dir:./uploads}") String baseDir) {
        this.baseDir = baseDir;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = Path.of(baseDir).toAbsolutePath().normalize().toUri().toString();
        // Only image folders are public; school verification documents stay behind SchoolDocumentController.
        registry.addResourceHandler("/uploads/images/**")
                .addResourceLocations(location + "images/")
                .setCachePeriod(3600);
    }
}
