package com.fekozma.wallpaperchanger.database;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;

import com.fekozma.wallpaperchanger.util.FirebaseLogUtil;
import com.fekozma.wallpaperchanger.util.ImageUtil;

import java.util.*;
import java.util.stream.Collectors;

public class DBImage extends DBManager implements Parcelable {

	public static final String COL_IMAGE = "image";
	public static final String COL_TAGS = "tags";
	public static final String COL_FRAME_OFFSET_X = "frame_offset_x";
	public static final String COL_FRAME_OFFSET_Y = "frame_offset_y";
	public static final String COL_FRAME_SCALE = "frame_scale";
	public static final String COL_ENABLED = "enabled";
	public static final Creator<DBImage> CREATOR = new Creator<>() {
		@Override
		public DBImage createFromParcel(Parcel in) {
			return new DBImage(in);
		}

		@Override
		public DBImage[] newArray(int size) {
			return new DBImage[size];
		}
	};
	public static DBImage db = new DBImage();
	public String image;
	public String[] tags;
	public float frameOffsetX = 0.0f;
	public float frameOffsetY = 0.0f;
	public float frameScale = 1.0f;
	public boolean enabled = true;

	protected DBImage() {
	}

	private DBImage(String image, String[] tags) {
		this.image = image;
		this.tags = tags;
		this.frameOffsetX = 0.0f;
		this.frameOffsetY = 0.0f;
		this.frameScale = 1.0f;
		this.enabled = true;
	}

	protected DBImage(Parcel in) {
		image = in.readString();
		tags = in.createStringArray();
		frameOffsetX = in.readFloat();
		frameOffsetY = in.readFloat();
		frameScale = in.readFloat();
		enabled = in.readByte() != 0;
	}

	public List<DBImage> getImages() {
		synchronized (DBManager.DATABASE_NAME) {

			Cursor cursor = getReadableDatabase().query(TABLES.IMAGES.name, TABLES.IMAGES.getColumns(), null, null, null, null, DBImage.COL_IMAGE + " DESC");

			return getImages(cursor);
		}
	}

	private List<DBImage> getImages(Cursor cursor) {
		List<DBImage> images = new ArrayList<>();

		if (cursor != null && cursor.moveToFirst()) {
			do {
				DBImage dbImage = new DBImage();

				// Get the image column (assuming it's stored as a String path or Base64)
				dbImage.image = cursor.getString(cursor.getColumnIndexOrThrow(COL_IMAGE));

				// Get the tags column (assuming it's stored as a comma-separated string)
				String tagsString = cursor.getString(cursor.getColumnIndexOrThrow(COL_TAGS));
				if (!tagsString.isEmpty()) {
					dbImage.tags = tagsString.split(",\\s*"); // split by comma and optional spaces
				} else {
					dbImage.tags = new String[0];
				}

				// Get reframing data
				int offsetXIndex = cursor.getColumnIndex(COL_FRAME_OFFSET_X);
				int offsetYIndex = cursor.getColumnIndex(COL_FRAME_OFFSET_Y);
				int scaleIndex = cursor.getColumnIndex(COL_FRAME_SCALE);
				
				if (offsetXIndex != -1) {
					dbImage.frameOffsetX = cursor.getFloat(offsetXIndex);
				}
				if (offsetYIndex != -1) {
					dbImage.frameOffsetY = cursor.getFloat(offsetYIndex);
				}
				if (scaleIndex != -1) {
					dbImage.frameScale = cursor.getFloat(scaleIndex);
				}

				// Get enabled status
				int enabledIndex = cursor.getColumnIndex(COL_ENABLED);
				if (enabledIndex != -1) {
					dbImage.enabled = cursor.getInt(enabledIndex) == 1;
				}

				images.add(dbImage);
			} while (cursor.moveToNext());

			cursor.close();
		}
		return images;
	}

	public DBImage setImage(String image, String[] tags) {
		SQLiteDatabase db = getWritableDatabase();

		if (tags == null) {
			tags = new String[0];
		}

		// Join tags into a single comma-separated string
		String tagsString = String.join(",", tags);

		ContentValues values = new ContentValues();
		values.put(COL_IMAGE, image);
		values.put(COL_TAGS, tagsString);

		// Insert into the database
		db.insert(TABLES.IMAGES.name, null, values);
		db.close();

		return new DBImage(image, tags);
	}

	public void upsertImage(String image, String[] tags) {
		int rowsAffected;
		synchronized (DBManager.DATABASE_NAME) {

			SQLiteDatabase db = getWritableDatabase();

			if (tags == null) {
				tags = new String[0];
			}

			// Join tags into a single comma-separated string
			String tagsString = String.join(",", tags);

			ContentValues values = new ContentValues();
			values.put(COL_TAGS, tagsString);

			// Update tags where image matches
			rowsAffected = db.update(TABLES.IMAGES.name, values, COL_IMAGE + " = ?", new String[]{image});
			db.close();
		}

		if (rowsAffected == 0) {
			// Optional: Insert if image not found
			setImage(image, tags);
		}
	}

	public void upsertImageTag(DBImage org, String newTag) {
		Set<String> tags = new HashSet<>();
		org = getImageByName(org.image);
		tags.addAll(Arrays.stream(org.tags).collect(Collectors.toList()));
		tags.add(newTag);
		upsertImage(org.image, tags.toArray(new String[0]));
	}

	public void removeImageTag(DBImage org, String deleteTag) {
		Set<String> tags = new HashSet<>();
		org = getImageByName(org.image);
		tags.addAll(Arrays.stream(org.tags).collect(Collectors.toList()));
		tags.remove(deleteTag);
		upsertImage(org.image, tags.toArray(new String[0]));
	}

	public DBImage[] getImages(DBImage[] images) {
		return Arrays.stream(images).map(image -> getImageByName(image.image)).collect(Collectors.toList()).toArray(new DBImage[0]);
	}

	public DBImage[] getImages(List<String> imagesNames) {
		return imagesNames.stream().map(imageName -> getImageByName(imageName)).collect(Collectors.toList()).toArray(new DBImage[0]);
	}

	public DBImage getImageByName(String imageName) {
		DBImage dbImage = null;

		synchronized (DBManager.DATABASE_NAME) {

			Cursor cursor = getReadableDatabase().query(
				TABLES.IMAGES.name,                         // Table name
				TABLES.IMAGES.getColumns(),                  // Columns to return
				COL_IMAGE + " = ?",                          // WHERE clause
				new String[]{imageName},                     // WHERE arguments
				null,                                        // groupBy
				null,                                        // having
				null,                                        // orderBy
				"1"                                          // Limit to 1 result
			);

			if (cursor != null && cursor.moveToFirst()) {
				dbImage = new DBImage();

				// Get the image column
				dbImage.image = cursor.getString(cursor.getColumnIndexOrThrow(COL_IMAGE));

				// Get the tags column (assuming it's stored as a comma-separated string)
				String tagsString = cursor.getString(cursor.getColumnIndexOrThrow(COL_TAGS));
				if (!tagsString.isEmpty()) {
					dbImage.tags = tagsString.split(",\\s*"); // split by comma and optional spaces
				} else {
					dbImage.tags = new String[0];
				}

				// Get reframing data
				int offsetXIndex = cursor.getColumnIndex(COL_FRAME_OFFSET_X);
				int offsetYIndex = cursor.getColumnIndex(COL_FRAME_OFFSET_Y);
				int scaleIndex = cursor.getColumnIndex(COL_FRAME_SCALE);
				
				if (offsetXIndex != -1) {
					dbImage.frameOffsetX = cursor.getFloat(offsetXIndex);
				}
				if (offsetYIndex != -1) {
					dbImage.frameOffsetY = cursor.getFloat(offsetYIndex);
				}
				if (scaleIndex != -1) {
					dbImage.frameScale = cursor.getFloat(scaleIndex);
				}

				// Get enabled status
				int enabledIndex = cursor.getColumnIndex(COL_ENABLED);
				if (enabledIndex != -1) {
					dbImage.enabled = cursor.getInt(enabledIndex) == 1;
				}

				cursor.close();
			}
		}

		return dbImage; // Returns null if not found
	}

	public void updateImageFraming(String imageName, float offsetX, float offsetY, float scale) {
		synchronized (DBManager.DATABASE_NAME) {
			SQLiteDatabase db = getWritableDatabase();

			ContentValues values = new ContentValues();
			values.put(COL_FRAME_OFFSET_X, offsetX);
			values.put(COL_FRAME_OFFSET_Y, offsetY);
			values.put(COL_FRAME_SCALE, scale);

			db.update(TABLES.IMAGES.name, values, COL_IMAGE + " = ?", new String[]{imageName});
			db.close();
		}
	}

	public void resetImageFraming(String imageName) {
		updateImageFraming(imageName, 0.0f, 0.0f, 1.0f);
	}

	@Override
	public int describeContents() {
		return 0;
	}

	@Override
	public void writeToParcel(@NonNull Parcel dest, int i) {
		dest.writeString(image);
		dest.writeStringArray(tags);
		dest.writeFloat(frameOffsetX);
		dest.writeFloat(frameOffsetY);
		dest.writeFloat(frameScale);
		dest.writeByte((byte) (enabled ? 1 : 0));
	}

	public boolean deleteImages(DBImage[] selected) {
		boolean success = false;
		synchronized (DBManager.DATABASE_NAME) {

			SQLiteDatabase db = getWritableDatabase();
			db.beginTransaction();
			try {
				for (DBImage image : selected) {
					db.delete(TABLES.IMAGES.name, COL_IMAGE + " = ?", new String[]{image.image});
				}
				db.setTransactionSuccessful();
				success = true;
			} finally {
				db.endTransaction();
				db.close();
			}

			if (success) {

				//delete images from storage
				boolean tmpSuccess;
				for (DBImage dbImage : selected) {
					DBLocations.db.deleteLocations(new String[]{dbImage.image});
					tmpSuccess = ImageUtil.getImageFromAppstorage(dbImage).map((image) -> {
						return image.delete();

					}).orElse(true);
					if (!tmpSuccess) {
						success = false;
					}
				}
			}
		}
		FirebaseLogUtil.logImagesDeleteEvent();

		return success;
	}

	@Override
	public boolean equals(Object o) {
		if (o == null || getClass() != o.getClass()) return false;
		DBImage dbImage = (DBImage) o;
		return Objects.equals(image, dbImage.image);
	}

	@Override
	public int hashCode() {
		return Objects.hashCode(image);
	}

	public void deleteTags(DBImage[] selected) {
		for (DBImage dbImage : selected) {
			upsertImage(dbImage.image, new String[0]);
			DBLocations.db.deleteLocations(new String[]{dbImage.image});
		}
	}

	public List<DBImage> getImageByTag(ImageStaticTags tag) {
		synchronized (DBManager.DATABASE_NAME) {

			Cursor cursor = getReadableDatabase().query(
				TABLES.IMAGES.name,                          // Table name
				TABLES.IMAGES.getColumns(),                  // Columns to return
				COL_TAGS + " LIKE ?",                        // WHERE clause
				new String[]{"%" + tag.getInternalName() + "%"},               // WHERE arguments
				null,                                        // groupBy
				null,                                        // having
				null                                        // orderBy
			);
			return getImages(cursor);
		}

	}

	public long getImagesCount() {
		return DatabaseUtils.queryNumEntries(db.getReadableDatabase(), TABLES.IMAGES.name);
	}

	/**
	 * Migrates legacy visible-name tags to internal-name format.
	 * This handles databases imported from v4 that used visible names like "midday", "clear sky"
	 * instead of internal names like "TIME_MIDDAY", "WEATHER_CLEAR".
	 */
	public void migrateLegacyTags() {
		synchronized (DBManager.DATABASE_NAME) {
			List<DBImage> allImages = getImages();
			int migratedCount = 0;
			int totalTagsConverted = 0;

			for (DBImage image : allImages) {
				boolean needsUpdate = false;
				String[] newTags = new String[image.tags.length];

				for (int i = 0; i < image.tags.length; i++) {
					String originalTag = image.tags[i];
					String convertedTag = convertVisibleTagToInternalTag(originalTag);

					if (!convertedTag.equals(originalTag)) {
						needsUpdate = true;
						totalTagsConverted++;
						DBLog.db.addLog(DBLog.LEVELS.DEBUG, "Migrating tag '" + originalTag + "' → '" + convertedTag + "' for image: " + image.image);
					}

					newTags[i] = convertedTag;
				}

				if (needsUpdate) {
					upsertImage(image.image, newTags);
					migratedCount++;
				}
			}

			if (migratedCount > 0) {
				DBLog.db.addLog(DBLog.LEVELS.INFO, "Tag migration completed: " + migratedCount + " images updated, " + totalTagsConverted + " tags converted");
			}
		}
	}

	/**
	 * Converts a visible tag name to its internal format.
	 * If the tag is already in internal format or can't be matched, returns it unchanged.
	 */
	private String convertVisibleTagToInternalTag(String visibleTag) {
		// Try all categories to find a match
		for (ImageCategories category : ImageCategories.values()) {
			List<String> internalNames = category.getTagsInternalName();
			List<String> visibleNames = category.getTagsPresentationName();

			// Check for case-insensitive match on visible names
			for (int i = 0; i < visibleNames.size(); i++) {
				if (visibleNames.get(i).equalsIgnoreCase(visibleTag)) {
					// Found a match, return the internal name
					return internalNames.get(i);
				}
			}
		}

		// No match found or already in internal format, return as-is
		return visibleTag;
	}

	public void setImageEnabled(String imageName, boolean enabled) {
		synchronized (DBManager.DATABASE_NAME) {
			SQLiteDatabase db = getWritableDatabase();

			ContentValues values = new ContentValues();
			values.put(COL_ENABLED, enabled ? 1 : 0);

			db.update(TABLES.IMAGES.name, values, COL_IMAGE + " = ?", new String[]{imageName});
			db.close();
		}
	}

	public void setImagesEnabled(DBImage[] images, boolean enabled) {
		synchronized (DBManager.DATABASE_NAME) {
			SQLiteDatabase db = getWritableDatabase();
			db.beginTransaction();
			try {
				ContentValues values = new ContentValues();
				values.put(COL_ENABLED, enabled ? 1 : 0);

				for (DBImage image : images) {
					db.update(TABLES.IMAGES.name, values, COL_IMAGE + " = ?", new String[]{image.image});
				}
				db.setTransactionSuccessful();
			} finally {
				db.endTransaction();
				db.close();
			}
		}
	}

	public List<DBImage> getEnabledImages() {
		synchronized (DBManager.DATABASE_NAME) {
			Cursor cursor = getReadableDatabase().query(
				TABLES.IMAGES.name, 
				TABLES.IMAGES.getColumns(), 
				COL_ENABLED + " = ?", 
				new String[]{"1"}, 
				null, 
				null, 
				DBImage.COL_IMAGE + " DESC"
			);
			return getImages(cursor);
		}
	}
}
