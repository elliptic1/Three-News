package com.tbse.threenews;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.squareup.picasso.Picasso;

/** One of the three story panes: image, outlet + time, headline. Tap opens the article. */
public class NewsStoryFragment extends Fragment {

    private String link;
    private String source;

    @Nullable
    @Override
    public View onCreateView(LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        final View v = inflater.inflate(R.layout.news_story_fragment, container, false);
        v.setOnClickListener(view -> {
            if (StoryLinks.open(requireContext(), link)) {
                UsageAnalytics.sourceEvent(requireContext(), "article_open", source);
            }
        });
        v.setClickable(false);
        return v;
    }

    void bind(String headline, String attribution, String imageUrl, String link, String source) {
        final View v = getView();
        if (v == null) {
            return;
        }
        this.link = link;
        this.source = source;
        final TextView headlineTV = v.findViewById(R.id.headline);
        final TextView sourceTV = v.findViewById(R.id.source_line);
        final ImageView image = v.findViewById(R.id.story_image);
        headlineTV.setText(headline);
        sourceTV.setText(attribution);
        sourceTV.setVisibility(View.VISIBLE);
        v.findViewById(R.id.caption).setVisibility(View.VISIBLE);
        image.setContentDescription(headline);
        v.setContentDescription(getString(R.string.open_article_desc, headline, attribution));
        v.setClickable(true);
        if (imageUrl != null && !imageUrl.isEmpty()) {
            Picasso.get().load(imageUrl).placeholder(R.drawable.loading).error(R.drawable.loading)
                    .fit().centerCrop().into(image);
        } else {
            Picasso.get().cancelRequest(image);
            image.setImageResource(R.drawable.loading);
        }
    }

    void clear() {
        final View v = getView();
        if (v == null) {
            return;
        }
        link = null;
        source = null;
        v.setClickable(false);
        ((TextView) v.findViewById(R.id.headline)).setText("");
        v.findViewById(R.id.source_line).setVisibility(View.GONE);
        v.findViewById(R.id.caption).setVisibility(View.GONE);
        final ImageView image = v.findViewById(R.id.story_image);
        Picasso.get().cancelRequest(image);
        image.setImageResource(R.drawable.loading);
    }
}
