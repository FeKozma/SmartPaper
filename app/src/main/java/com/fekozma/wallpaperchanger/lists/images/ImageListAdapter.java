package com.fekozma.wallpaperchanger.lists.images;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.GestureDetector;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.PopupMenu;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentActivity;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import com.fekozma.wallpaperchanger.MainActivity;
import com.fekozma.wallpaperchanger.R;
import com.fekozma.wallpaperchanger.database.DBImage;
import com.fekozma.wallpaperchanger.database.DBLocations;
import com.fekozma.wallpaperchanger.database.ImageCategories;
import com.fekozma.wallpaperchanger.database.ImageStaticTags;
import com.fekozma.wallpaperchanger.databinding.ImageListDialogBinding;
import com.fekozma.wallpaperchanger.lists.tags.TagsListAdapter;
import com.fekozma.wallpaperchanger.util.ContextUtil;
import com.fekozma.wallpaperchanger.util.GestureUtil;
import com.fekozma.wallpaperchanger.util.ImageUtil;
import com.google.android.flexbox.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class ImageListAdapter extends RecyclerView.Adapter<ImageListViewHolder> {

	List<ListImageItem> allImages;
	List<ListImageItem> filteredImages;
	Consumer<Integer> onSelectionChange;
	private ImageListDialogBinding ImageListDialogBinding;
	
	// Filter states
	public enum StatusFilter { ALL, ENABLED, DISABLED, FRAMED, UNTAGGED }
	private StatusFilter currentStatusFilter = StatusFilter.ALL;
	private Set<ImageCategories> selectedCategories = new HashSet<>();

	public ImageListAdapter(Consumer<Integer> onSelectionChange) {
		this.onSelectionChange = onSelectionChange;
		allImages = DBImage.db.getImages().stream().map(ListImageItem::new).collect(Collectors.toList());
		filteredImages = new ArrayList<>(allImages);
	}

	@NonNull
	@Override
	public ImageListViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
		return new ImageListViewHolder(LayoutInflater.from(parent.getContext()).inflate(R.layout.image_list_item, parent, false));
	}

	@Override
	public void onBindViewHolder(@NonNull ImageListViewHolder holder, int position) {
		ListImageItem item = filteredImages.get(holder.getBindingAdapterPosition());
		holder.setImage(item.image);
		holder.setSelected(item.selected);

		long count = 0;
		for (ImageCategories category : ImageCategories.values()) {
			if (!ImageCategories.getSelections(category, item.image).isEmpty()) {
				count++;
			}
		}

		int locations = DBLocations.db.getLocationByImageName(item.image.image).size();
		holder.setNumberTag(item.image.tags.length + locations);
		holder.setNumberCat((int) count + (locations > 0 ? 1 : 0));
		holder.itemView.setOnClickListener(v -> {
			if (getSelected().length == 0) {
				viewImage(v, holder.getBindingAdapterPosition());
			} else {
				item.selected = !item.selected;
				notifyItemChanged(holder.getBindingAdapterPosition());
				onSelectionChange.accept(nrSelections());
			}
		});

		holder.itemView.setOnLongClickListener(new View.OnLongClickListener() {
			@Override
			public boolean onLongClick(View view) {
				item.selected = !item.selected;
				notifyItemChanged(holder.getBindingAdapterPosition());
				onSelectionChange.accept(nrSelections());
				return false;
			}
		});
	}

	private boolean viewImage(View view, int i) {
		ImageListDialogBinding binding = com.fekozma.wallpaperchanger.databinding.ImageListDialogBinding.inflate(LayoutInflater.from(view.getContext()));

		MainActivity.forceNavbar();
		FlexboxLayoutManager layoutManager = new FlexboxLayoutManager(view.getContext());

		layoutManager.setFlexDirection(FlexDirection.ROW);
		layoutManager.setFlexWrap(FlexWrap.WRAP);
		layoutManager.setAlignItems(AlignItems.STRETCH);
		layoutManager.setJustifyContent(JustifyContent.FLEX_START);

		// Set up RecyclerView
		binding.imageItemDialogList.setLayoutManager(layoutManager);

		AlertDialog dialog = new AlertDialog.Builder(view.getContext())
			.setView(binding.getRoot())
			.setOnDismissListener(new DialogInterface.OnDismissListener() {
				@Override
				public void onDismiss(DialogInterface dialogInterface) {
					filteredImages.get(i).image = DBImage.db.getImageByName(filteredImages.get(i).image.image);
					notifyItemChanged(i);
					MainActivity.freeNavbar();
				}
			})
			.create();

		setImageDialogContent(view, binding, i, dialog);

		dialog.show();
		dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));


		return false;
	}


	private AlertDialog setImageDialogContent(View view, ImageListDialogBinding binding, int i, AlertDialog dialog) {
		// Load image and apply framing if set
		DBImage currentImage = filteredImages.get(i).image;
		
		// Check if image has custom framing
		boolean hasCustomFraming = currentImage.frameScale != 1.0f || 
								   currentImage.frameOffsetX != 0.0f || 
								   currentImage.frameOffsetY != 0.0f;
		
		ImageUtil.getImageFromAppstorage(currentImage).ifPresentOrElse((file) -> {
			if (hasCustomFraming) {
				// Load with custom framing applied
				binding.imageItemDialogImage.setScaleType(ImageView.ScaleType.MATRIX);
				
				Glide.with(ContextUtil.getContext())
					.asBitmap()
					.load(file)
					.into(new CustomTarget<Bitmap>() {
						@Override
						public void onResourceReady(@NonNull Bitmap resource, @Nullable Transition<? super Bitmap> transition) {
							applyFramingToDialogImage(binding.imageItemDialogImage, resource, currentImage);
						}

						@Override
						public void onLoadCleared(@Nullable Drawable placeholder) {
							binding.imageItemDialogImage.setImageDrawable(placeholder);
						}
					});
			} else {
				// Use standard centerCrop for non-framed images
				binding.imageItemDialogImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
				Glide.with(ContextUtil.getContext())
					.load(file)
					.into(binding.imageItemDialogImage);
			}
		}, () -> {
			binding.imageItemDialogImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
			binding.imageItemDialogImage.setImageResource(R.drawable.ic_launcher_background);
		});

		TagsListAdapter tagsListAdapter = new TagsListAdapter(new DBImage[]{filteredImages.get(i).image}, (FragmentActivity) view.getContext());

		binding.imageItemDialogList.setAdapter(tagsListAdapter);

		binding.menu.setOnClickListener(view1 -> {
			PopupMenu popupMenu = new PopupMenu(view1.getContext(), view1);
			popupMenu.getMenuInflater().inflate(R.menu.image_dialog_menu, popupMenu.getMenu());

			// Set checkbox state based on current image
			popupMenu.getMenu().findItem(R.id.menu_toggle_enabled_single).setChecked(filteredImages.get(i).image.enabled);

			popupMenu.setOnMenuItemClickListener(item -> {
				int itemId = item.getItemId();
				if (itemId == R.id.menu_reframe_image) {
					showReframingDialog(view, i, binding, dialog);
					return true;
				} else if (itemId == R.id.menu_toggle_enabled_single) {
					// Toggle enabled state for this image
					boolean newState = !item.isChecked();
					item.setChecked(newState);
					DBImage.db.setImageEnabled(filteredImages.get(i).image.image, newState);
					filteredImages.get(i).image.enabled = newState;
					// Also update in allImages
					String imageName = filteredImages.get(i).image.image;
					for (ListImageItem item2 : allImages) {
						if (item2.image.image.equals(imageName)) {
							item2.image.enabled = newState;
							break;
						}
					}
					notifyItemChanged(i);
					return true;
				} else if (itemId == R.id.menu_remove_image) {
					DBImage.db.deleteImages(new DBImage[]{filteredImages.get(i).image});
					// Remove from both lists
					String imageName = filteredImages.get(i).image.image;
					allImages.removeIf(item2 -> item2.image.image.equals(imageName));
					filteredImages.remove(i);
					notifyItemRemoved(i);
					if (i == filteredImages.size()) {
						if (i == 0) {
							dialog.dismiss();
						} else {
							binding.previous.callOnClick();
						}

					} else {
						binding.next.callOnClick();
					}
					return true;
				} else if (itemId == R.id.menu_remove_tags) {
					DBImage.db.deleteTags(new DBImage[]{filteredImages.get(i).image});
					filteredImages.get(i).image.tags = new String[0];
					// Also update in allImages
					String imageName = filteredImages.get(i).image.image;
					for (ListImageItem item2 : allImages) {
						if (item2.image.image.equals(imageName)) {
							item2.image.tags = new String[0];
							break;
						}
					}
					notifyItemChanged(i);
					binding.imageItemDialogList.setAdapter(new TagsListAdapter(new DBImage[]{filteredImages.get(i).image}, (FragmentActivity) view.getContext()));
					return true;
				}
				return false;
			});

			popupMenu.show();
		});

		binding.close.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View view) {
				dialog.dismiss();
			}
		});


		// navigation

		GestureDetector gestureDetector = GestureUtil.getGestureDetector(dialog.getContext(), new GestureUtil.DialogSwipeListener() {

			@Override
			public void swipeLeft() {
				if (i == filteredImages.size() - 1) {
					return;
				}
				filteredImages.get(i).image = DBImage.db.getImageByName(filteredImages.get(i).image.image);
				notifyItemChanged(i);
				setImageDialogContent(view, binding, i + 1, dialog);
			}

			@Override
			public void swipeRight() {
				if (i == 0) {
					return;
				}
				filteredImages.get(i).image = DBImage.db.getImageByName(filteredImages.get(i).image.image);
				notifyItemChanged(i);
				setImageDialogContent(view, binding, i - 1, dialog);
			}
		});
		binding.rootView.setOnTouchListener((v, event) ->
			gestureDetector.onTouchEvent(event)
		);

		if (i == filteredImages.size() - 1) {
			binding.next.setVisibility(View.GONE);
		} else {
			binding.next.setVisibility(View.VISIBLE);
			binding.next.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					filteredImages.get(i).image = DBImage.db.getImageByName(filteredImages.get(i).image.image);
					notifyItemChanged(i);
					setImageDialogContent(view, binding, i + 1, dialog);
				}
			});
		}

		if (i == 0) {
			binding.previous.setVisibility(View.GONE);
		} else {
			binding.previous.setVisibility(View.VISIBLE);

			binding.previous.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					filteredImages.get(i).image = DBImage.db.getImageByName(filteredImages.get(i).image.image);
					notifyItemChanged(i);
					setImageDialogContent(view, binding, i - 1, dialog);
				}
			});
		}

		return dialog;
	}

	private int nrSelections() {
		return (int) filteredImages.stream().filter(image -> image.selected).count();
	}

	@Override
	public int getItemCount() {
		return filteredImages.size();
	}
	
	/**
	 * Apply filters to the image list
	 */
	public void applyFilters() {
		filteredImages.clear();
		
		for (ListImageItem item : allImages) {
			if (matchesFilters(item.image)) {
				filteredImages.add(item);
			}
		}
		
		notifyDataSetChanged();
	}
	
	/**
	 * Check if an image matches current filters
	 */
	private boolean matchesFilters(DBImage image) {
		// Status filter
		switch (currentStatusFilter) {
			case ENABLED:
				if (!image.enabled) return false;
				break;
			case DISABLED:
				if (image.enabled) return false;
				break;
			case FRAMED:
				boolean hasCustomFraming = image.frameScale != 1.0f || 
										   image.frameOffsetX != 0.0f || 
										   image.frameOffsetY != 0.0f;
				if (!hasCustomFraming) return false;
				break;
			case UNTAGGED:
				if (image.tags.length > 0) return false;
				break;
			case ALL:
			default:
				// No status filtering
				break;
		}
		
		// Category filter - image must have at least one tag from ANY selected category
		if (!selectedCategories.isEmpty()) {
			boolean matchesAnyCategory = false;
			
			for (ImageCategories category : selectedCategories) {
				List<ImageStaticTags> selections = ImageCategories.getSelections(category, image);
				int locationCount = DBLocations.db.getLocationByImageName(image.image).size();
				
				if (!selections.isEmpty() || (category == ImageCategories.LOCATION && locationCount > 0)) {
					matchesAnyCategory = true;
					break;
				}
			}
			
			if (!matchesAnyCategory) {
				return false;
			}
		}
		
		return true;
	}
	
	/**
	 * Set status filter
	 */
	public void setStatusFilter(StatusFilter filter) {
		this.currentStatusFilter = filter;
		applyFilters();
	}
	
	/**
	 * Toggle category filter
	 */
	public void toggleCategoryFilter(ImageCategories category) {
		if (selectedCategories.contains(category)) {
			selectedCategories.remove(category);
		} else {
			selectedCategories.add(category);
		}
		applyFilters();
	}
	
	/**
	 * Clear all category filters
	 */
	public void clearCategoryFilters() {
		selectedCategories.clear();
		applyFilters();
	}
	
	/**
	 * Check if a category is currently selected
	 */
	public boolean isCategorySelected(ImageCategories category) {
		return selectedCategories.contains(category);
	}
	
	/**
	 * Get count of images matching filters
	 */
	public int getFilteredCount() {
		return filteredImages.size();
	}
	
	/**
	 * Check if any filters are active
	 */
	public boolean hasActiveFilters() {
		return currentStatusFilter != StatusFilter.ALL || !selectedCategories.isEmpty();
	}

	public DBImage[] getSelected() {
		return filteredImages.stream().filter(image -> image.selected).map(image -> image.image).toArray(DBImage[]::new);
	}

	public void notifySelectedRemovedImage() {
		List<DBImage> selections = List.of(getSelected());
		
		// Remove from allImages
		List<ListImageItem> copyAllImages = new ArrayList<>(this.allImages);
		for (int i = copyAllImages.size() - 1; i >= 0; i--) {
			if (selections.contains(copyAllImages.get(i).image)) {
				this.allImages.remove(i);
			}
		}
		
		// Remove from filteredImages
		List<ListImageItem> copyFiltered = new ArrayList<>(this.filteredImages);
		for (int i = copyFiltered.size() - 1; i >= 0; i--) {
			if (selections.contains(copyFiltered.get(i).image)) {
				this.filteredImages.remove(i);
				notifyItemRemoved(i);
			}
		}
		
		onSelectionChange.accept(0);
	}

	public void notifySelectedRemovedTags() {
		List<DBImage> selections = List.of(getSelected());
		
		// Update in allImages
		for (ListImageItem item : allImages) {
			if (selections.contains(item.image)) {
				item.selected = false;
				item.image.tags = new String[0];
			}
		}
		
		// Update in filteredImages
		List<ListImageItem> copyFiltered = new ArrayList<>(this.filteredImages);
		for (int i = copyFiltered.size() - 1; i >= 0; i--) {
			if (selections.contains(copyFiltered.get(i).image)) {
				this.filteredImages.get(i).selected = false;
				this.filteredImages.get(i).image.tags = new String[0];
				notifyItemChanged(i);
			}
		}
		
		onSelectionChange.accept(0);
		
		// Reapply filters in case untagged filter is active
		applyFilters();
	}

	public void clearSelections() {
		List<DBImage> selections = List.of(getSelected());
		
		// Clear in allImages
		for (ListImageItem item : allImages) {
			if (selections.contains(item.image)) {
				item.selected = false;
			}
		}
		
		// Clear in filteredImages
		List<ListImageItem> copyFiltered = new ArrayList<>(this.filteredImages);
		for (int i = copyFiltered.size() - 1; i >= 0; i--) {
			if (selections.contains(copyFiltered.get(i).image)) {
				this.filteredImages.get(i).selected = false;
				notifyItemChanged(i);
			}
		}
		
		onSelectionChange.accept(0);
	}

	public void notifyItemAdded(DBImage dbImage) {
		ListImageItem newItem = new ListImageItem(dbImage);
		allImages.add(0, newItem);
		
		// Check if it matches current filters
		if (matchesFilters(dbImage)) {
			filteredImages.add(0, newItem);
			notifyItemInserted(0);
		}
	}

	public void openReframingForImage(DBImage image, View parentView) {
		// Find the index of this image in filteredImages
		for (int i = 0; i < filteredImages.size(); i++) {
			if (filteredImages.get(i).image.equals(image)) {
				showReframingDialog(parentView, i);
				break;
			}
		}
	}

	public void openReframingForImages(DBImage[] imagesToFrame, View parentView) {
		if (imagesToFrame == null || imagesToFrame.length == 0) {
			return;
		}
		showMultiImageReframingDialog(parentView, imagesToFrame);
	}

	private void showReframingDialog(View view, int imageIndex) {
		showReframingDialog(view, imageIndex, null, null);
	}

	private void showReframingDialog(View view, int imageIndex, ImageListDialogBinding parentDialogBinding, AlertDialog parentDialog) {
		com.fekozma.wallpaperchanger.databinding.DialogReframeImageBinding reframingBinding = 
			com.fekozma.wallpaperchanger.databinding.DialogReframeImageBinding.inflate(LayoutInflater.from(view.getContext()));

		AlertDialog reframingDialog = new AlertDialog.Builder(view.getContext())
			.setView(reframingBinding.getRoot())
			.create();

		// Hide navigation elements for single image
		reframingBinding.reframingPrevious.setVisibility(View.GONE);
		reframingBinding.reframingNext.setVisibility(View.GONE);
		reframingBinding.reframingCounter.setVisibility(View.GONE);
		reframingBinding.reframingSave.setText("Save");

		// Load image
		ImageUtil.getImageFromAppstorage(filteredImages.get(imageIndex).image).ifPresent((file) -> {
			Glide.with(ContextUtil.getContext())
				.load(file)
				.into(reframingBinding.reframingImageView);
		});

		// Set current framing
		DBImage currentImage = filteredImages.get(imageIndex).image;
		reframingBinding.reframingImageView.post(() -> {
			reframingBinding.reframingImageView.setFraming(
				currentImage.frameOffsetX, 
				currentImage.frameOffsetY, 
				currentImage.frameScale
			);
		});

		// Track current framing values
		final float[] currentFraming = {currentImage.frameOffsetX, currentImage.frameOffsetY, currentImage.frameScale};

		reframingBinding.reframingImageView.setOnFramingChangeListener((offsetX, offsetY, scale) -> {
			currentFraming[0] = offsetX;
			currentFraming[1] = offsetY;
			currentFraming[2] = scale;
		});

		// Reset button
		reframingBinding.reframingReset.setOnClickListener(v -> {
			reframingBinding.reframingImageView.resetFraming();
			currentFraming[0] = 0.0f;
			currentFraming[1] = 0.0f;
			currentFraming[2] = 1.0f;
		});

		// Cancel button
		reframingBinding.reframingCancel.setOnClickListener(v -> {
			reframingDialog.dismiss();
		});

		// Save button
		reframingBinding.reframingSave.setOnClickListener(v -> {
			DBImage.db.updateImageFraming(
				filteredImages.get(imageIndex).image.image,
				currentFraming[0],
				currentFraming[1],
				currentFraming[2]
			);
			
			// Update in both lists
			String imageName = filteredImages.get(imageIndex).image.image;
			filteredImages.get(imageIndex).image.frameOffsetX = currentFraming[0];
			filteredImages.get(imageIndex).image.frameOffsetY = currentFraming[1];
			filteredImages.get(imageIndex).image.frameScale = currentFraming[2];
			
			for (ListImageItem item : allImages) {
				if (item.image.image.equals(imageName)) {
					item.image.frameOffsetX = currentFraming[0];
					item.image.frameOffsetY = currentFraming[1];
					item.image.frameScale = currentFraming[2];
					break;
				}
			}
			
			// Refresh the image in the grid to show it's been framed
			notifyItemChanged(imageIndex);
			
			// If this was opened from the image detail dialog, refresh it too
			if (parentDialogBinding != null) {
				refreshDialogImage(parentDialogBinding, imageIndex);
			}
			
			reframingDialog.dismiss();
		});

		reframingDialog.show();
		reframingDialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
		reframingDialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
	}

	private void showMultiImageReframingDialog(View view, DBImage[] imagesToFrame) {
		com.fekozma.wallpaperchanger.databinding.DialogReframeImageBinding reframingBinding = 
			com.fekozma.wallpaperchanger.databinding.DialogReframeImageBinding.inflate(LayoutInflater.from(view.getContext()));

		AlertDialog reframingDialog = new AlertDialog.Builder(view.getContext())
			.setView(reframingBinding.getRoot())
			.create();

		final int[] currentImageIndex = {0};
		final float[][] framingData = new float[imagesToFrame.length][3]; // offsetX, offsetY, scale for each image

		// Initialize framing data from database
		for (int i = 0; i < imagesToFrame.length; i++) {
			framingData[i][0] = imagesToFrame[i].frameOffsetX;
			framingData[i][1] = imagesToFrame[i].frameOffsetY;
			framingData[i][2] = imagesToFrame[i].frameScale;
		}

		// Load first image
		loadImageInReframingDialog(reframingBinding, imagesToFrame[0], framingData[0]);

		// Update counter
		updateReframingCounter(reframingBinding, currentImageIndex[0], imagesToFrame.length);

		// Update navigation button visibility
		updateNavigationButtons(reframingBinding, currentImageIndex[0], imagesToFrame.length);

		// Listen for framing changes
		reframingBinding.reframingImageView.setOnFramingChangeListener((offsetX, offsetY, scale) -> {
			framingData[currentImageIndex[0]][0] = offsetX;
			framingData[currentImageIndex[0]][1] = offsetY;
			framingData[currentImageIndex[0]][2] = scale;
		});

		// Previous button
		reframingBinding.reframingPrevious.setOnClickListener(v -> {
			if (currentImageIndex[0] > 0) {
				currentImageIndex[0]--;
				loadImageInReframingDialog(reframingBinding, imagesToFrame[currentImageIndex[0]], framingData[currentImageIndex[0]]);
				updateReframingCounter(reframingBinding, currentImageIndex[0], imagesToFrame.length);
				updateNavigationButtons(reframingBinding, currentImageIndex[0], imagesToFrame.length);
			}
		});

		// Next button
		reframingBinding.reframingNext.setOnClickListener(v -> {
			if (currentImageIndex[0] < imagesToFrame.length - 1) {
				currentImageIndex[0]++;
				loadImageInReframingDialog(reframingBinding, imagesToFrame[currentImageIndex[0]], framingData[currentImageIndex[0]]);
				updateReframingCounter(reframingBinding, currentImageIndex[0], imagesToFrame.length);
				updateNavigationButtons(reframingBinding, currentImageIndex[0], imagesToFrame.length);
			}
		});

		// Reset button
		reframingBinding.reframingReset.setOnClickListener(v -> {
			reframingBinding.reframingImageView.resetFraming();
			framingData[currentImageIndex[0]][0] = 0.0f;
			framingData[currentImageIndex[0]][1] = 0.0f;
			framingData[currentImageIndex[0]][2] = 1.0f;
		});

		// Cancel button
		reframingBinding.reframingCancel.setOnClickListener(v -> {
			reframingDialog.dismiss();
		});

		// Save button
		reframingBinding.reframingSave.setOnClickListener(v -> {
			// Save all framing data
			for (int i = 0; i < imagesToFrame.length; i++) {
				DBImage.db.updateImageFraming(
					imagesToFrame[i].image,
					framingData[i][0],
					framingData[i][1],
					framingData[i][2]
				);
				imagesToFrame[i].frameOffsetX = framingData[i][0];
				imagesToFrame[i].frameOffsetY = framingData[i][1];
				imagesToFrame[i].frameScale = framingData[i][2];

				// Update in both lists
				for (ListImageItem item : allImages) {
					if (item.image.image.equals(imagesToFrame[i].image)) {
						item.image.frameOffsetX = framingData[i][0];
						item.image.frameOffsetY = framingData[i][1];
						item.image.frameScale = framingData[i][2];
						break;
					}
				}
				
				for (int j = 0; j < filteredImages.size(); j++) {
					if (filteredImages.get(j).image.image.equals(imagesToFrame[i].image)) {
						filteredImages.get(j).image.frameOffsetX = framingData[i][0];
						filteredImages.get(j).image.frameOffsetY = framingData[i][1];
						filteredImages.get(j).image.frameScale = framingData[i][2];
						notifyItemChanged(j);
						break;
					}
				}
			}
			
			reframingDialog.dismiss();
		});

		reframingDialog.show();
		reframingDialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
		reframingDialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
	}

	private void loadImageInReframingDialog(com.fekozma.wallpaperchanger.databinding.DialogReframeImageBinding binding, 
											 DBImage image, float[] framing) {
		// Load image
		ImageUtil.getImageFromAppstorage(image).ifPresent((file) -> {
			Glide.with(ContextUtil.getContext())
				.load(file)
				.into(binding.reframingImageView);
		});

		// Set framing after image loads
		binding.reframingImageView.post(() -> {
			binding.reframingImageView.setFraming(framing[0], framing[1], framing[2]);
		});
	}

	private void updateReframingCounter(com.fekozma.wallpaperchanger.databinding.DialogReframeImageBinding binding, 
										int currentIndex, int total) {
		binding.reframingCounter.setText((currentIndex + 1) + " / " + total);
	}

	private void updateNavigationButtons(com.fekozma.wallpaperchanger.databinding.DialogReframeImageBinding binding, 
										 int currentIndex, int total) {
		// Hide/show navigation based on position
		binding.reframingPrevious.setEnabled(currentIndex > 0);
		binding.reframingNext.setEnabled(currentIndex < total - 1);
		
		// Update save button text and navigation visibility
		if (total == 1) {
			// Single image - hide navigation, simple "Save" button
			binding.reframingSave.setText("Save");
			binding.reframingPrevious.setVisibility(View.GONE);
			binding.reframingNext.setVisibility(View.GONE);
			binding.reframingCounter.setVisibility(View.GONE);
		} else {
			// Multiple images - show navigation and update button text
			binding.reframingPrevious.setVisibility(View.VISIBLE);
			binding.reframingNext.setVisibility(View.VISIBLE);
			binding.reframingCounter.setVisibility(View.VISIBLE);
			
			if (currentIndex < total - 1) {
				binding.reframingSave.setText(R.string.save_and_next);
			} else {
				binding.reframingSave.setText("Save All");
			}
		}
	}

	private void refreshDialogImage(ImageListDialogBinding binding, int imageIndex) {
		DBImage currentImage = filteredImages.get(imageIndex).image;
		
		// Check if image has custom framing
		boolean hasCustomFraming = currentImage.frameScale != 1.0f || 
								   currentImage.frameOffsetX != 0.0f || 
								   currentImage.frameOffsetY != 0.0f;
		
		ImageUtil.getImageFromAppstorage(currentImage).ifPresent((file) -> {
			if (hasCustomFraming) {
				// Load with custom framing applied
				binding.imageItemDialogImage.setScaleType(ImageView.ScaleType.MATRIX);
				
				Glide.with(ContextUtil.getContext())
					.asBitmap()
					.load(file)
					.into(new CustomTarget<Bitmap>() {
						@Override
						public void onResourceReady(@NonNull Bitmap resource, @Nullable Transition<? super Bitmap> transition) {
							applyFramingToDialogImage(binding.imageItemDialogImage, resource, currentImage);
						}

						@Override
						public void onLoadCleared(@Nullable Drawable placeholder) {
							binding.imageItemDialogImage.setImageDrawable(placeholder);
						}
					});
			} else {
				// Use standard centerCrop for non-framed images
				binding.imageItemDialogImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
				Glide.with(ContextUtil.getContext())
					.load(file)
					.into(binding.imageItemDialogImage);
			}
		});
	}

	private void applyFramingToDialogImage(ImageView imageView, Bitmap bitmap, DBImage dbImage) {
		imageView.setImageBitmap(bitmap);
		
		// Wait for the view to be laid out
		imageView.post(() -> {
			int viewWidth = imageView.getWidth();
			int viewHeight = imageView.getHeight();
			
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
			
			imageView.setImageMatrix(matrix);
		});
	}

	private class ListImageItem {
		public DBImage image;
		public boolean selected;

		public ListImageItem(DBImage image) {
			this.image = image;
			this.selected = false;
		}
	}
}
