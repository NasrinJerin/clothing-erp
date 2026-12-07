package com.clothing.erp.service;

import com.clothing.erp.exception.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class FileStorageService {

	private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp", "gif");
	private static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024;

	private final Path productsUploadDir;

	public FileStorageService(@Value("${erp.upload.dir:./uploads}") String uploadDir) {
		this.productsUploadDir = Paths.get(uploadDir, "products").toAbsolutePath().normalize();
	}

	public String storeProductImage(MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw new BadRequestException("Please select an image file to upload.");
		}
		if (file.getSize() > MAX_FILE_SIZE_BYTES) {
			throw new BadRequestException("Image size must be 5 MB or smaller.");
		}

		String extension = resolveExtension(file.getOriginalFilename(), file.getContentType());
		if (!ALLOWED_EXTENSIONS.contains(extension)) {
			throw new BadRequestException("Only JPG, PNG, WEBP, or GIF images are allowed.");
		}

		try {
			Files.createDirectories(productsUploadDir);
			String filename = "dress-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12) + "." + extension;
			Path target = productsUploadDir.resolve(filename).normalize();
			if (!target.startsWith(productsUploadDir)) {
				throw new BadRequestException("Invalid upload path.");
			}
			try (InputStream in = file.getInputStream()) {
				Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
			}
			return "/uploads/products/" + filename;
		} catch (IOException ex) {
			throw new BadRequestException("Failed to save image file: " + ex.getMessage());
		}
	}

	private String resolveExtension(String originalName, String contentType) {
		if (originalName != null && originalName.contains(".")) {
			String ext = originalName.substring(originalName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT).trim();
			if (ALLOWED_EXTENSIONS.contains(ext)) {
				return ext;
			}
		}
		if (contentType != null) {
			return switch (contentType.toLowerCase(Locale.ROOT)) {
				case "image/jpeg", "image/jpg" -> "jpg";
				case "image/png" -> "png";
				case "image/webp" -> "webp";
				case "image/gif" -> "gif";
				default -> "";
			};
		}
		return "";
	}
}
