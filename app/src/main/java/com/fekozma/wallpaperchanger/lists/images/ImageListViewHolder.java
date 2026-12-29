package com.fekozma.wallpaperchanger.lists.images;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import com.fekozma.wallpaperchanger.R;
import com.fekozma.wallpaperchanger.database.DBImage;
import com.fekozma.wallpaperchanger.util.ContextUtil;
import com.fekozma.wallpaperchanger.util.ImageUtil;


public class ImageListViewHolder extends RecyclerView.ViewHolder {
	private final ImageView image;
	private final View selection;
	private final View bubbleTag;
	private final TextView bubbleTagNr;
	private final View bubbleCat;
	private final TextView bubbleCatNr;
	private final ImageView framedIndicator;

	public ImageListViewHolder(@NonNull View itemView) {
		super(itemView);
		image = itemView.findViewById(R.id.image_item_imageview);
		selection = itemView.findViewById(R.id.image_item_selection);
		bubbleTag = itemView.findViewById(R.id.image_list_item_nr_tags_bubble);
		bubbleTagNr = itemView.findViewById(R.id.image_list_item_nr_tags_text);
		bubbleTag.setVisibility(View.GONE);

		bubbleCat = itemView.findViewById(R.id.image_list_item_nr_categories_bubble);
		bubbleCatNr = itemView.findViewById(R.id.image_list_item_nr_categories_text);
		bubbleCat.setVisibility(View.GONE);

		framedIndicator = itemView.findViewById(R.id.image_list_item_framed_indicator);
	}

	public void setImage(DBImage dbImage) {
		// Check if images should be hidden
		boolean hideImages = com.fekozma.wallpaperchanger.util.SharedPreferencesUtil.getBoolean(
			com.fekozma.wallpaperchanger.util.SharedPreferencesUtil.KEYS.HIDE_IMAGE_THUMBNAILS
		);
		
		// Apply gray overlay if image is disabled
		if (!dbImage.enabled) {
			image.setAlpha(0.3f);
			image.setColorFilter(android.graphics.Color.GRAY, android.graphics.PorterDuff.Mode.MULTIPLY);
		} else {
			image.setAlpha(1.0f);
			image.clearColorFilter();
		}
		
		if (hideImages) {
			// Hide the image by setting it to transparent or a placeholder
			image.setImageDrawable(null);
			image.setBackgroundColor(0xFF333333); // Dark gray background
			framedIndicator.setVisibility(View.GONE);
		} else {
			// Normal behavior - load and display the image
			ImageUtil.getImageFromAppstorage(dbImage).ifPresentOrElse((file) -> {
				image.setBackground(null);
				// Check if image has custom framing
				boolean hasCustomFraming = dbImage.frameScale != 1.0f || 
										   dbImage.frameOffsetX != 0.0f || 
										   dbImage.frameOffsetY != 0.0f;
				
				if (hasCustomFraming) {
					// Load with custom framing applied
					image.setScaleType(ImageView.ScaleType.MATRIX);
					
					Glide.with(ContextUtil.getContext())
						.asBitmap()
						.load(file)
						.into(new CustomTarget<Bitmap>() {
							@Override
							public void onResourceReady(@NonNull Bitmap resource, @Nullable Transition<? super Bitmap> transition) {
								applyFramingToImage(resource, dbImage);
							}

							@Override
							public void onLoadCleared(@Nullable Drawable placeholder) {
								image.setImageDrawable(placeholder);
							}
						});
				} else {
					// Use standard centerCrop for non-framed images
					image.setScaleType(ImageView.ScaleType.CENTER_CROP);
					Glide.with(ContextUtil.getContext())
						.load(file)
						.into(image);
				}
			}, () -> {
				image.setBackground(null);
				image.setScaleType(ImageView.ScaleType.CENTER_CROP);
				image.setImageResource(R.drawable.ic_launcher_background);
			});

			// Show indicator if image has been reframed
			if (dbImage.frameScale != 1.0f || dbImage.frameOffsetX != 0.0f || dbImage.frameOffsetY != 0.0f) {
				framedIndicator.setVisibility(View.VISIBLE);
			} else {
				framedIndicator.setVisibility(View.GONE);
			}
		}
	}

	private void applyFramingToImage(Bitmap bitmap, DBImage dbImage) {
		image.setImageBitmap(bitmap);
		
		// Wait for the view to be laid out
		image.post(() -> {
			int viewWidth = image.getWidth();
			int viewHeight = image.getHeight();
			
			if (viewWidth == 0 || viewHeight == 0) {
				return;
			}
			
			int imageWidth = bitmap.getWidth();
			int imageHeight = bitmap.getHeight();
			
			Matrix matrix = new Matrix();
			
			// Calculate base scaling to fill the view (like centerCrop)
			float scaleX = (float) viewWidth / imageWidth;
			float scaleY = (float) viewHeight / imageHeight;
			float baseScale = Math.max(scaleX, scaleY);
			
			// Apply base scale
			matrix.postScale(baseScale, baseScale);
			
			// Center the image
			float scaledWidth = imageWidth * baseScale;
			float scaledHeight = imageHeight * baseScale;
			float dx = (viewWidth - scaledWidth) / 2f;
			float dy = (viewHeight - scaledHeight) / 2f;
			matrix.postTranslate(dx, dy);
			
			// Apply user's custom transformations
			float userScale = dbImage.frameScale;
			float userTranslateX = dbImage.frameOffsetX * viewWidth;
			float userTranslateY = dbImage.frameOffsetY * viewHeight;
			
			matrix.postScale(userScale, userScale, viewWidth / 2f, viewHeight / 2f);
			matrix.postTranslate(userTranslateX, userTranslateY);
			
			image.setImageMatrix(matrix);
		});
	}

	public void setSelected(boolean selected) {
		if (selected) {
			selection.setVisibility(View.VISIBLE);
		} else {
			selection.setVisibility(View.GONE);
		}
	}

	public void setDim(int height, int width) {
		image.getLayoutParams().height = height;
		image.getLayoutParams().width = width;
		selection.getLayoutParams().height = height;
		selection.getLayoutParams().width = width;
	}

	public void setNumberTag(int tags) {
		bubbleTag.setVisibility(View.VISIBLE);
		String message;
		if (tags == 0) {
			message = "No tags";
		} else if (tags == 1) {
			message = "1 tag";
		} else {
			message = tags + " tags";
		}

		bubbleTagNr.setText(message);
	}

	public void setNumberCat(int categories) {
		String message;
		if (categories == 0) {
			bubbleCat.setVisibility(View.GONE);
			return;
		} else if (categories == 1) {
			message = "1 category";
		} else {
			message = categories + " categories";
		}
		bubbleCat.setVisibility(View.VISIBLE);

		bubbleCatNr.setText(message);
	}

}
