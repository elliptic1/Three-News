package com.tbse.threenews;

import android.animation.ValueAnimator;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.fragment.app.Fragment;

import com.squareup.picasso.Callback;
import com.squareup.picasso.Picasso;
import com.squareup.picasso.RequestCreator;

import java.util.Objects;

/** An edge-to-edge photo with a caption and article action. */
public class NewsStoryFragment extends Fragment {

    private record Caption(String headline, String outlet, String imageUrl, String link,
                           String source, long publishedSeconds) {}

    private Caption requestedStory;
    private Caption displayedStory;
    private ImageView photo;
    private ImageView nextPhoto;
    private View caption;
    private TextView headline;
    private TextView outlet;
    private ValueAnimator zoom;
    private String displayedImageUrl;
    private boolean hasPhoto;
    private boolean fitPhoto;
    private boolean displayedFit;
    private boolean animatePhoto;
    private boolean crossfade = true;
    private boolean showOutlet = true;
    private boolean showAge;

    @Nullable
    @Override
    public View onCreateView(LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        final View view = inflater.inflate(R.layout.news_story_fragment, container, false);
        photo = view.findViewById(R.id.story_image);
        nextPhoto = view.findViewById(R.id.incoming_story_image);
        caption = view.findViewById(R.id.caption);
        headline = view.findViewById(R.id.headline);
        outlet = view.findViewById(R.id.source_line);
        view.setOnClickListener(v -> {
            final Caption story = displayedStory;
            if (story != null && StoryLinks.open(requireContext(), story.link())) {
                UsageAnalytics.sourceEvent(requireContext(), "article_open", story.source());
            }
        });
        view.setOnLongClickListener(v -> {
            ((MainNewsActivity) requireActivity()).showNewsMenu();
            return true;
        });
        view.setClickable(false);
        view.setLongClickable(false);
        return view;
    }

    void setCaptionInsets(Insets safeArea) {
        if (caption == null) {
            return;
        }
        final int inset = getResources().getDimensionPixelSize(R.dimen.story_caption_inset);
        caption.setPadding(inset + safeArea.left, caption.getPaddingTop(),
                inset + safeArea.right, inset + safeArea.bottom);
    }

    void applySettings(SharedPreferences prefs, boolean animate) {
        if (getView() == null) {
            return;
        }
        final int textSize = switch (prefs.getString(NewsSettings.HEADLINE_SIZE, "medium")) {
            case "small" -> R.dimen.story_headline_small;
            case "large" -> R.dimen.story_headline_large;
            default -> R.dimen.story_headline_size;
        };
        headline.setTextSize(TypedValue.COMPLEX_UNIT_PX, getResources().getDimensionPixelSize(textSize));
        final String shading = prefs.getString(NewsSettings.CAPTION_SCRIM, "medium");
        caption.setBackgroundResource("strong".equals(shading)
                ? R.drawable.story_caption_scrim_strong : R.drawable.story_caption_scrim);
        caption.getBackground().mutate().setAlpha(switch (shading) {
            case "none" -> 0;
            case "light" -> 130;
            default -> 255;
        });

        showOutlet = prefs.getBoolean(NewsSettings.SHOW_OUTLET, true);
        showAge = prefs.getBoolean(NewsSettings.SHOW_STORY_AGE, false);
        updateStoryAge();
        crossfade = !"instant".equals(prefs.getString(NewsSettings.PHOTO_TRANSITION, "crossfade"));
        if (!crossfade) {
            photo.animate().cancel();
            photo.setAlpha(1f);
        }
        animatePhoto = animate && prefs.getBoolean(NewsSettings.PHOTO_MOTION, false);
        final boolean fit = "fit".equals(prefs.getString(NewsSettings.PHOTO_SCALE, "fill"));
        if (fitPhoto != fit) {
            fitPhoto = fit;
            if (requestedStory != null) {
                loadStory(requestedStory);
            }
        }
        updateMotion();
    }

    void bind(String headline, String outlet, String imageUrl, String link, String source,
              long publishedSeconds) {
        final Caption story = new Caption(headline, outlet, imageUrl, link, source, publishedSeconds);
        if (getView() != null && !story.equals(requestedStory)) {
            loadStory(story);
        }
    }

    private void loadStory(Caption story) {
        requestedStory = story;
        resetLayers();

        final String imageUrl = story.imageUrl();
        if (displayedStory != null && displayedFit == fitPhoto && Objects.equals(imageUrl, displayedImageUrl)) {
            showCaption(story);
            return;
        }
        if (displayedStory == null) {
            setPhotoScale(photo, false);
            photo.setImageResource(R.drawable.fallback_story);
            showCaption(story);
            if (TextUtils.isEmpty(imageUrl)) {
                displayedImageUrl = imageUrl;
                displayedFit = fitPhoto;
                return;
            }
        }
        if (TextUtils.isEmpty(imageUrl)) {
            setPhotoScale(nextPhoto, false);
            nextPhoto.setImageResource(R.drawable.fallback_story);
            showPhoto(false);
            return;
        }

        // Leave the old image and headline together until the new image is ready.
        setPhotoScale(nextPhoto, fitPhoto);
        final RequestCreator request = Picasso.get().load(imageUrl).noPlaceholder().noFade()
                .error(R.drawable.fallback_story).fit();
        (fitPhoto ? request.centerInside() : request.centerCrop()).into(nextPhoto, new Callback() {
            @Override
            public void onSuccess() {
                showPhoto(true);
            }

            @Override
            public void onError(Exception e) {
                setPhotoScale(nextPhoto, false);
                showPhoto(false);
            }
        });
    }

    private void setPhotoScale(ImageView layer, boolean fit) {
        layer.setScaleType(fit ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
        layer.setBackgroundColor(fit ? requireContext().getColor(R.color.story_surface) : 0);
    }

    private void showPhoto(boolean loaded) {
        final boolean fade = crossfade && displayedStory != null;
        stopMotion();
        final ImageView previous = photo;
        photo = nextPhoto;
        nextPhoto = previous;
        hasPhoto = loaded;
        displayedImageUrl = requestedStory.imageUrl();
        displayedFit = fitPhoto;
        showCaption(requestedStory);

        if (fade) {
            photo.animate().alpha(1f).setDuration(300)
                    .withEndAction(() -> previous.setImageDrawable(null)).start();
        } else {
            photo.setAlpha(1f);
            previous.setImageDrawable(null);
        }
        updateMotion();
    }

    private void updateMotion() {
        if (!animatePhoto || fitPhoto || displayedFit || !hasPhoto
                || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ValueAnimator.areAnimatorsEnabled())) {
            stopMotion();
        } else if (zoom == null) {
            final ImageView movingPhoto = photo;
            zoom = ValueAnimator.ofFloat(1f, 1.08f);
            zoom.setDuration(24_000);
            zoom.setInterpolator(new AccelerateDecelerateInterpolator());
            zoom.setRepeatCount(ValueAnimator.INFINITE);
            zoom.setRepeatMode(ValueAnimator.REVERSE);
            zoom.addUpdateListener(animation -> {
                final float scale = (float) animation.getAnimatedValue();
                movingPhoto.setScaleX(scale);
                movingPhoto.setScaleY(scale);
                // Keep the pan within the overscan created by the zoom.
                movingPhoto.setTranslationX((scale - 1f) * movingPhoto.getWidth() * 0.18f);
                movingPhoto.setTranslationY((1f - scale) * movingPhoto.getHeight() * 0.12f);
            });
            zoom.start();
        }
    }

    private void stopMotion() {
        if (zoom != null) {
            zoom.cancel();
            zoom = null;
            photo.setScaleX(1f);
            photo.setScaleY(1f);
            photo.setTranslationX(0f);
            photo.setTranslationY(0f);
        }
    }

    private void showCaption(Caption story) {
        displayedStory = story;
        headline.setText(story.headline());
        updateStoryAge();
        caption.setVisibility(View.VISIBLE);
        final View view = requireView();
        view.setFocusable(true);
        view.setClickable(true);
        if (!view.isLongClickable()) {
            view.setLongClickable(true);
            ViewCompat.replaceAccessibilityAction(view,
                    AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_LONG_CLICK,
                    getString(R.string.news_menu), (v, args) -> v.performLongClick());
        }
    }

    void updateStoryAge() {
        if (displayedStory == null) {
            return;
        }
        final String source = showOutlet ? displayedStory.outlet() : "";
        final CharSequence age = showAge ? storyAge(displayedStory.publishedSeconds()) : "";
        CharSequence metadata = source;
        if (TextUtils.isEmpty(source)) {
            metadata = age;
        } else if (!TextUtils.isEmpty(age)) {
            metadata = getString(R.string.story_metadata, source, age);
        }
        if (!TextUtils.equals(outlet.getText(), metadata)) {
            outlet.setText(metadata);
        }
        final boolean hasMetadata = !TextUtils.isEmpty(metadata);
        outlet.setVisibility(hasMetadata ? View.VISIBLE : View.GONE);
        final View view = requireView();
        final String description = hasMetadata
                ? getString(R.string.open_article_desc, displayedStory.headline(), metadata)
                : getString(R.string.open_article_headline_desc, displayedStory.headline());
        if (!TextUtils.equals(view.getContentDescription(), description)) {
            view.setContentDescription(description);
        }
    }

    private CharSequence storyAge(long publishedSeconds) {
        if (publishedSeconds <= 0) {
            return "";
        }
        final long publishedMillis = publishedSeconds * 1000L;
        final long now = System.currentTimeMillis();
        if (now - publishedMillis < DateUtils.MINUTE_IN_MILLIS) {
            return getString(R.string.story_just_now);
        }
        return DateUtils.getRelativeTimeSpanString(publishedMillis, now, DateUtils.MINUTE_IN_MILLIS,
                DateUtils.FORMAT_ABBREV_RELATIVE);
    }

    private void resetLayers() {
        photo.animate().cancel();
        photo.setAlpha(1f);
        Picasso.get().cancelRequest(nextPhoto);
        nextPhoto.setImageDrawable(null);
        nextPhoto.setAlpha(0f);
        nextPhoto.bringToFront();
        caption.bringToFront();
    }

    void clear() {
        final View view = getView();
        if (view == null || requestedStory == null) {
            return;
        }
        resetLayers();
        stopMotion();
        photo.setImageDrawable(null);
        photo.setBackgroundColor(0);
        hasPhoto = false;
        displayedImageUrl = null;
        requestedStory = null;
        displayedStory = null;
        caption.setVisibility(View.GONE);
        view.setContentDescription(null);
        view.setClickable(false);
        view.setLongClickable(false);
        ViewCompat.removeAccessibilityAction(view,
                AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_LONG_CLICK.getId());
        view.setFocusable(false);
    }

    @Override
    public void onDestroyView() {
        clear();
        photo = null;
        nextPhoto = null;
        caption = null;
        headline = null;
        outlet = null;
        super.onDestroyView();
    }
}
