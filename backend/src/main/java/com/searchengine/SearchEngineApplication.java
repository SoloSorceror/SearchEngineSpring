package com.searchengine;

import com.searchengine.config.CacheProperties;
import com.searchengine.config.InstanceProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Entry point for the Distributed Search Engine backend application.
 */
@SpringBootApplication
@EnableConfigurationProperties({InstanceProperties.class, CacheProperties.class})
public class SearchEngineApplication {

    public static void main(String[] args) {
        SpringApplication.run(SearchEngineApplication.class, args);
    }
}
