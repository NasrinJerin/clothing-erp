package com.clothing.erp.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

@Configuration
public class WebRouteConfig implements WebMvcConfigurer {

	@Value("${erp.upload.dir:./uploads}")
	private String uploadDir;

	@Override
	public void addViewControllers(ViewControllerRegistry registry) {
		registry.addViewController("/shop").setViewName("forward:/index.html");
		registry.addViewController("/client").setViewName("forward:/index.html");
		registry.addViewController("/shop.html").setViewName("forward:/index.html");
		registry.addViewController("/erp").setViewName("forward:/erp.html");
		registry.addViewController("/admin").setViewName("forward:/erp.html");
	}

	@Override
	public void addResourceHandlers(ResourceHandlerRegistry registry) {
		String location = Paths.get(uploadDir).toAbsolutePath().normalize().toUri().toString();
		if (!location.endsWith("/")) {
			location = location + "/";
		}
		registry.addResourceHandler("/uploads/**")
				.addResourceLocations(location);
	}
}
