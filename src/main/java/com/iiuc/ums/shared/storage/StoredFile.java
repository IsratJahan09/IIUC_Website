package com.iiuc.ums.shared.storage;

/**
 * A saved upload.
 *
 * @param path         path relative to the upload folder (random name, never the user's filename)
 * @param originalName cleaned original filename, used only as the download name
 */
public record StoredFile(String path, String originalName, String contentType) {
}
