package com.fekozma.wallpaperchanger.lists.tags;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.fragment.app.FragmentActivity;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.fekozma.wallpaperchanger.R;
import com.fekozma.wallpaperchanger.database.DBImage;
import com.fekozma.wallpaperchanger.database.DBLocations;
import com.fekozma.wallpaperchanger.database.ImageCategories;
import com.fekozma.wallpaperchanger.jobs.conditions.ConditionalImagesAndTags;
import com.fekozma.wallpaperchanger.util.ContextUtil;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class TagsListAdapter extends RecyclerView.Adapter<TagsListHolder> {

	private final FragmentActivity activity;
	private DBImage[] images;
	private List<TagItem> tags;

	public TagsListAdapter(DBImage[] images, FragmentActivity activity) {
		this.activity = activity;
		this.images = images;
		setTags();
	}

	@NonNull
	@Override
	public TagsListHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
		return new TagsListHolder(LayoutInflater.from(parent.getContext()).inflate(R.layout.tag_list_item, parent, false));
	}

	@Override
	public void onBindViewHolder(@NonNull TagsListHolder holder, int position) {
		if (tags.size() == holder.getBindingAdapterPosition()) {
			holder.setAdd(true, new View.OnClickListener() {
				@Override
				public void onClick(View view) {

					LayoutInflater inflater = LayoutInflater.from(view.getContext());
					View dialogView = inflater.inflate(R.layout.edit_tags_dialog, null);

					TabLayout tablayout = dialogView.findViewById(R.id.edit_tags_dialog_tablayout);
					ViewPager2 viewpager = dialogView.findViewById(R.id.edit_tags_dialog_viewpager2);

					viewpager.setBackgroundColor(Color.argb(21, 255, 255, 255));

					EditTagsDialogViewPageAdapter pageAdapter = new EditTagsDialogViewPageAdapter(images, activity.getSupportFragmentManager(), activity.getLifecycle());
					viewpager.setAdapter(pageAdapter);
					viewpager.setMinimumHeight(500);

					tablayout.setBackgroundColor(Color.TRANSPARENT);

					tablayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
						@Override
						public void onTabSelected(TabLayout.Tab tab) {

						}

						@Override
						public void onTabUnselected(TabLayout.Tab tab) {
							TextView tabTextView = (TextView) tab.view.getChildAt(1); // 0 = icon, 1 = text
							if (tabTextView != null) {
								tabTextView.setTextColor(ContextUtil.getContext().getColor(ImageCategories.values()[tab.getPosition()].getColor())); // Your color here
							}
						}

						@Override
						public void onTabReselected(TabLayout.Tab tab) {
							// Optional: handle reselect if needed
						}
					});

					new TabLayoutMediator(tablayout, viewpager, (tab, position) -> {
						ImageCategories cat = pageAdapter.getCategory(position);
						tab.setText(cat.getCategory());

						TextView tabTextView = (TextView) tab.view.getChildAt(1); // 0 = icon, 1 = text
						if (tabTextView != null) {
							tabTextView.setTextColor(ContextUtil.getContext().getColor(cat.getColor())); // Your color here
						}

						//tab.view.setBackgroundColor(ContextUtil.getContext().getColor(ImageCategories.values()[position].getColor()));
					}).attach();

					AlertDialog dialog = new AlertDialog.Builder(view.getContext())
						.setTitle("Add tags")
						.setView(dialogView)
						.setPositiveButton("close", (d, v) -> {
						})
						.setOnDismissListener(new DialogInterface.OnDismissListener() {
							@Override
							public void onDismiss(DialogInterface dialogInterface) {
								images = DBImage.db.getImages(images);
								setTags();
								notifyDataSetChanged();
							}
						}).create();
					dialog.getWindow().setBackgroundDrawableResource(R.drawable.dialog_background);

					dialog.show();
				}
			}, holder.getBindingAdapterPosition() == 0);
		} else {
			TagItem tag = tags.get(holder.getBindingAdapterPosition());

			holder.setTag(tag.tag);
			holder.setBackground(tag.color);
		}
	}

	@Override
	public int getItemCount() {
		return tags.size() + 1;
	}

	private void setTags() {
		tags = new ArrayList<>();
		
		// Collect all unique tags from all images
		List<String> allTagsOnImages = new ArrayList<>();
		for (DBImage image : images) {
			for (String tag : image.tags) {
				if (!allTagsOnImages.contains(tag)) {
					allTagsOnImages.add(tag);
				}
			}
		}
		
		// DEBUG: Log the tags we found
		android.util.Log.d("TagsListAdapter", "Found " + allTagsOnImages.size() + " unique tags: " + allTagsOnImages);
		
		// For each tag, determine its category and display it
		for (String tagInternalName : allTagsOnImages) {
			ImageCategories category = findCategoryForTag(tagInternalName);
			if (category != null) {
				String displayName = ImageCategories.getTagDisplayName(category, tagInternalName);
				this.tags.add(new TagItem(displayName, category.getColor()));
			} else {
				// DEBUG: Log tags that don't match any category
				android.util.Log.w("TagsListAdapter", "Tag '" + tagInternalName + "' doesn't match any category, displaying as-is");
				// Display the tag anyway with a default color
				this.tags.add(new TagItem(tagInternalName, com.fekozma.wallpaperchanger.R.color.weekday));
			}
		}
		
		// Add location tags for each image
		for (DBImage image : images) {
			List<DBLocations> locations = DBLocations.db.getLocationByImageName(image.image);
			for (DBLocations location : locations) {
				if (location.address != null && !location.address.isEmpty()) {
					// Check if we already added this location
					boolean alreadyAdded = false;
					for (TagItem existingTag : this.tags) {
						if (existingTag.tag.equals(location.address)) {
							alreadyAdded = true;
							break;
						}
					}
					if (!alreadyAdded) {
						this.tags.add(new TagItem(location.address, ImageCategories.LOCATION.getColor()));
					}
				}
			}
		}
		
		// DEBUG: Log final tag count
		android.util.Log.d("TagsListAdapter", "Displaying " + this.tags.size() + " total tags");
	}
	
	private ImageCategories findCategoryForTag(String tagInternalName) {
		for (ImageCategories category : ImageCategories.values()) {
			if (category.getCondition() instanceof ConditionalImagesAndTags) {
				ConditionalImagesAndTags conditionalImagesAndTags = (ConditionalImagesAndTags) category.getCondition();
				if (conditionalImagesAndTags.getTags(Arrays.asList(images)).contains(tagInternalName)) {
					return category;
				}
			} else {
				// Check if tag is in this category's tag list (by internal name)
				List<String> categoryTags = category.getTagsInternalName();
				if (categoryTags.contains(tagInternalName)) {
					return category;
				}
				
				// Also check by visible name (for legacy/imported databases)
				List<String> categoryVisibleNames = category.getTagsPresentationName();
				if (categoryVisibleNames.contains(tagInternalName)) {
					return category;
				}
				
				// Also check case-insensitive match on visible names
				for (int i = 0; i < categoryVisibleNames.size(); i++) {
					if (categoryVisibleNames.get(i).equalsIgnoreCase(tagInternalName)) {
						return category;
					}
				}
			}
		}
		return null;
	}

	private class TagItem {
		String tag;
		int color;

		TagItem(String tag, int color) {
			this.tag = tag;
			this.color = color;
		}
	}
}
