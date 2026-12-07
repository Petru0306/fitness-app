package com.odyssey.fitnessapp.data.local

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.ImageFormat
import io.github.vinceglb.filekit.compressImage

/** Turns a picture from the camera or gallery into what the app stores and uploads. */
interface ImageProcessor {
    /**
     * Re-encodes as JPEG, upright, at most [MAX_SIDE] px. Re-encoding also drops the original's
     * metadata, including the GPS location phones write into photos.
     */
    suspend fun prepare(bytes: ByteArray): ByteArray

    /** A small JPEG for grids. */
    suspend fun thumbnail(bytes: ByteArray): ByteArray

    companion object {
        const val MAX_SIDE = 1600
        const val THUMBNAIL_SIDE = 480
    }
}

class FileKitImageProcessor : ImageProcessor {
    override suspend fun prepare(bytes: ByteArray): ByteArray = FileKit.compressImage(
        bytes = bytes,
        imageFormat = ImageFormat.JPEG,
        quality = 85,
        maxWidth = ImageProcessor.MAX_SIDE,
        maxHeight = ImageProcessor.MAX_SIDE,
    )

    override suspend fun thumbnail(bytes: ByteArray): ByteArray = FileKit.compressImage(
        bytes = bytes,
        imageFormat = ImageFormat.JPEG,
        quality = 80,
        maxWidth = ImageProcessor.THUMBNAIL_SIDE,
        maxHeight = ImageProcessor.THUMBNAIL_SIDE,
    )
}
