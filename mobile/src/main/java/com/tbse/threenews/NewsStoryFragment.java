package com.tbse.threenews;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.fragment.app.Fragment;

import com.squareup.picasso.Callback;
import com.squareup.picasso.Picasso;

import java.util.Objects;

/** An edge-to-edge photo with a caption and article action. */
public class NewsStoryFragment extends Fragment {

    private record Caption(String headline, String outlet, String imageUrl, String link, String source) {}

    private Caption requestedStory;
    private Caption displayedStory;
    private ImageView photo;
    private ImageView nextPhoto;
    private View caption;
    private TextView headline;
    private TextView outlet;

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
        final int inset = getResources().getDimensionPixelSize(R.dimen.story_caption_inset);
        caption.setPadding(inset + safeArea.left, caption.getPaddingTop(),
                inset + safeArea.right, inset + safeArea.bottom);
    }

    void bind(String headline, String outlet, String imageUrl, String link, String source) {
        final Caption story = new Caption(headline, outlet, imageUrl, link, source);
        if (getView() == null || story.equals(requestedStory)) {
            return;
        }
        requestedStory = story;
        resetLayers();

        if (displayedStory != null && Objects.equals(story.imageUrl(), displayedStory.imageUrl())) {
            showCaption(story);
            return;
        }
        if (displayedStory == null) {
            photo.setImageResource(R.drawable.fallback_story);
            showCaption(story);
            if (imageUrl == null || imageUrl.isEmpty()) {
                return;
            }
        }
        if (imageUrl == null || imageUrl.isEmpty()) {
            nextPhoto.setImageResource(R.drawable.fallback_story);
            showPhoto();
            return;
        }

        // Leave the old image and headline together until the new image is ready.
        Picasso.get().load(imageUrl).noPlaceholder().noFade().error(R.drawable.fallback_story)
                .fit().centerCrop().into(nextPhoto, new Callback() {
                    @Override
                    public void onSuccess() {
                        showPhoto();
                    }

                    @Override
                    public void onError(Exception e) {
                        showPhoto();
                    }
                });
    }

    private void showPhoto() {
        final boolean fade = displayedStory != null;
        final ImageView previous = photo;
        photo = nextPhoto;
        nextPhoto = previous;
        showCaption(requestedStory);

        if (fade) {
            photo.animate().alpha(1f).setDuration(300)
                    .withEndAction(() -> previous.setImageDrawable(null)).start();
        } else {
            photo.setAlpha(1f);
        }
    }

    private void showCaption(Caption story) {
        displayedStory = story;
        headline.setText(story.headline());
        outlet.setText(story.outlet());
        caption.setVisibility(View.VISIBLE);
        final View view = requireView();
        view.setContentDescription(getString(R.string.open_article_desc, story.headline(), story.outlet()));
        view.setFocusable(true);
        view.setClickable(true);
        view.setLongClickable(true);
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
        photo.setImageDrawable(null);
        requestedStory = null;
        displayedStory = null;
        caption.setVisibility(View.GONE);
        view.setContentDescription(null);
        view.setClickable(false);
        view.setLongClickable(false);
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
