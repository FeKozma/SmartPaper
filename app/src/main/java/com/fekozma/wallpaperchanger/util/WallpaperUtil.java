package com.fekozma.wallpaperchanger.util;

import com.google.firebase.crashlytics.FirebaseCrashlytics;
import android.app.WallpaperManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.media.ExifInterface;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import com.fekozma.wallpaperchanger.database.DBImage;
import com.fekozma.wallpaperchanger.database.DBLog;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

public class WallpaperUtil {
	private static final String TAG = "WallpaperUtil";

	public static void setWallpaperFromFile(File jpgFile) {
		if (jpgFile == null || !jpgFile.exists()) {
			DBLog.db.addLog(DBLog.LEVELS.ERROR, "Error setting wallpaper; File does not exist: " + ((jpgFile == null) ? "null" : jpgFile.getName()));
			return;
		}
		
		// Get framing data from database
		DBImage dbImage = DBImage.db.getImageByName(jpgFile.getName());
		if (dbImage != null && (dbImage.frameScale != 1.0f || dbImage.frameOffsetX != 0.0f || dbImage.frameOffsetY != 0.0f)) {
			setWallpaperWithFraming(jpgFile, dbImage.frameOffsetX, dbImage.frameOffsetY, dbImage.frameScale);
		} else {
			setWallpaperWithoutFraming(jpgFile);
		}
	}

	private static void setWallpaperWithoutFraming(File jpgFile) {
		WallpaperManager wallpaperManager = WallpaperManager.getInstance(ContextUtil.getContext());
		FileInputStream fis = null;

		try {
			fis = new FileInputStream(jpgFile);
			Bitmap bitmap = BitmapFactory.decodeStream(fis);

			// Get EXIF orientation
			ExifInterface exif = new ExifInterface(jpgFile.getAbsolutePath());
			int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);

			// Rotate if needed
			bitmap = rotateBitmapIfNeeded(bitmap, orientation);

			// Set as wallpaper
			if (SharedPreferencesUtil.getBoolean(SharedPreferencesUtil.KEYS.ONLY_LOCKSCREEN)) {
				wallpaperManager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_LOCK);
			} else {
				wallpaperManager.setBitmap(bitmap);
			}
			DBLog.db.addLog(DBLog.LEVELS.DEBUG, "Updated wallpaper; " + jpgFile.getName());
			FirebaseLogUtil.logImageWallpaperEvent();

		} catch (IOException e) {
			FirebaseCrashlytics.getInstance().recordException(e);
			DBLog.db.addLog(DBLog.LEVELS.ERROR, "Error setting wallpaper: " + e.getMessage(), e);
		} finally {
			if (fis != null) {
				try {
					fis.close();
				} catch (IOException e) {
					FirebaseCrashlytics.getInstance().recordException(e);
					DBLog.db.addLog(DBLog.LEVELS.ERROR, "Error closing file in WallpaperUtil: " + e.getMessage(), e);
				}
			}
		}
	}

	private static void setWallpaperWithFraming(File jpgFile, float offsetX, float offsetY, float scale) {
		WallpaperManager wallpaperManager = WallpaperManager.getInstance(ContextUtil.getContext());
		FileInputStream fis = null;

		try {
			fis = new FileInputStream(jpgFile);
			Bitmap originalBitmap = BitmapFactory.decodeStream(fis);

			// Get EXIF orientation
			ExifInterface exif = new ExifInterface(jpgFile.getAbsolutePath());
			int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);

			// Rotate if needed
			originalBitmap = rotateBitmapIfNeeded(originalBitmap, orientation);

			// Get screen dimensions
			WindowManager wm = (WindowManager) ContextUtil.getContext().getSystemService(android.content.Context.WINDOW_SERVICE);
			DisplayMetrics displayMetrics = new DisplayMetrics();
			wm.getDefaultDisplay().getRealMetrics(displayMetrics);
			int screenWidth = displayMetrics.widthPixels;
			int screenHeight = displayMetrics.heightPixels;

			// Apply framing transformation
			Bitmap framedBitmap = applyFraming(originalBitmap, offsetX, offsetY, scale, screenWidth, screenHeight);

			// Set as wallpaper
			if (SharedPreferencesUtil.getBoolean(SharedPreferencesUtil.KEYS.ONLY_LOCKSCREEN)) {
				wallpaperManager.setBitmap(framedBitmap, null, true, WallpaperManager.FLAG_LOCK);
			} else {
				wallpaperManager.setBitmap(framedBitmap);
			}
			
			// Clean up
			if (framedBitmap != originalBitmap) {
				originalBitmap.recycle();
			}
			
			DBLog.db.addLog(DBLog.LEVELS.DEBUG, "Updated wallpaper with framing; " + jpgFile.getName());
			FirebaseLogUtil.logImageWallpaperEvent();

		} catch (IOException e) {
			FirebaseCrashlytics.getInstance().recordException(e);
			DBLog.db.addLog(DBLog.LEVELS.ERROR, "Error setting wallpaper: " + e.getMessage(), e);
		} finally {
			if (fis != null) {
				try {
					fis.close();
				} catch (IOException e) {
					FirebaseCrashlytics.getInstance().recordException(e);
					DBLog.db.addLog(DBLog.LEVELS.ERROR, "Error closing file in WallpaperUtil: " + e.getMessage(), e);
				}
			}
		}
	}

	private static Bitmap applyFraming(Bitmap source, float offsetX, float offsetY, float scale, int targetWidth, int targetHeight) {
		// Create output bitmap
		Bitmap output = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888);
		Canvas canvas = new Canvas(output);

		Matrix matrix = new Matrix();
		
		// Calculate scaling to fit screen while maintaining aspect ratio
		float sourceAspect = (float) source.getWidth() / source.getHeight();
		float targetAspect = (float) targetWidth / targetHeight;
		
		float baseScale;
		if (sourceAspect > targetAspect) {
			// Image is wider than screen
			baseScale = (float) targetHeight / source.getHeight();
		} else {
			// Image is taller than screen
			baseScale = (float) targetWidth / source.getWidth();
		}
		
		// Apply user scale on top of base scale
		float finalScale = baseScale * scale;
		
		// Calculate scaled dimensions
		float scaledWidth = source.getWidth() * finalScale;
		float scaledHeight = source.getHeight() * finalScale;
		
		// Center the image initially
		float centerX = (targetWidth - scaledWidth) / 2f;
		float centerY = (targetHeight - scaledHeight) / 2f;
		
		// Apply user offsets (normalized to screen dimensions)
		float translationX = centerX + (offsetX * targetWidth);
		float translationY = centerY + (offsetY * targetHeight);
		
		// Apply transformations
		matrix.postScale(finalScale, finalScale);
		matrix.postTranslate(translationX, translationY);
		
		// Draw the bitmap
		Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
		canvas.drawBitmap(source, matrix, paint);
		
		return output;
	}

	private static Bitmap rotateBitmapIfNeeded(Bitmap bitmap, int orientation) {
		Matrix matrix = new Matrix();

		switch (orientation) {
			case ExifInterface.ORIENTATION_ROTATE_90:
				matrix.postRotate(90);
				break;
			case ExifInterface.ORIENTATION_ROTATE_180:
				matrix.postRotate(180);
				break;
			case ExifInterface.ORIENTATION_ROTATE_270:
				matrix.postRotate(270);
				break;
			case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
				matrix.preScale(-1, 1);
				break;
			case ExifInterface.ORIENTATION_FLIP_VERTICAL:
				matrix.preScale(1, -1);
				break;
			default:
				return bitmap; // No rotation needed
		}

		try {
			Bitmap rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
			bitmap.recycle(); // Recycle old bitmap to free memory
			return rotated;
		} catch (OutOfMemoryError e) {
			// Fallback: return original
			DBLog.db.addLog(DBLog.LEVELS.ERROR, "OOM rotating bitmap: " + e.getMessage(), e);
			return bitmap;
		}
	}
}
