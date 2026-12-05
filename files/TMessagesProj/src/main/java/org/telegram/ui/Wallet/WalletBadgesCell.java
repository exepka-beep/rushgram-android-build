package org.telegram.ui.Wallet;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.Stars.StarsController;

import java.util.Locale;

/**
 * The two compact balance pills shown right under the profile action buttons:
 * a GRAM badge and a STARS badge, each followed by the amount.
 *
 * <p>There is deliberately no "Баланс" label — the asset icon and the number
 * speak for themselves, exactly like the reference profile screen.</p>
 */
public class WalletBadgesCell extends FrameLayout {

    public interface Delegate {
        void onBadgeClick(boolean stars);
    }

    private final int currentAccount;
    private final LinearLayout badges;
    private final TextView gramValue;
    private final TextView starsValue;
    private final Theme.ResourcesProvider resourcesProvider;

    public WalletBadgesCell(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider, Delegate delegate) {
        super(context);
        this.currentAccount = currentAccount;
        this.resourcesProvider = resourcesProvider;
        setClipChildren(false);
        setClipToPadding(false);

        badges = new LinearLayout(context);
        badges.setOrientation(LinearLayout.HORIZONTAL);
        badges.setGravity(Gravity.CENTER);
        addView(badges, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 14, 4, 14, 10));

        LinearLayout gramPill = new LinearLayout(context);
        gramValue = createPill(context, gramPill, false, delegate);
        badges.addView(gramPill, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 32, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));

        LinearLayout starsPill = new LinearLayout(context);
        starsValue = createPill(context, starsPill, true, delegate);
        badges.addView(starsPill, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 32, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
    }

    private TextView createPill(Context context, LinearLayout pill, boolean stars, Delegate delegate) {
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(getThemedColor(Theme.key_windowBackgroundWhite));
        bg.setCornerRadius(AndroidUtilities.dp(16));
        pill.setBackground(bg);
        pill.setPadding(AndroidUtilities.dp(10), 0, AndroidUtilities.dp(9), 0);
        ScaleStateListAnimator.apply(pill, 0.04f, 1.2f);
        pill.setOnClickListener(v -> {
            if (delegate != null) {
                delegate.onBadgeClick(stars);
            }
        });

        ImageView asset = new ImageView(context);
        asset.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        asset.setImageResource(stars ? R.drawable.settings_stars : R.drawable.mini_gram_14);
        asset.setColorFilter(stars ? 0xFFF5B32A : 0xFF2E9BFF);
        pill.addView(asset, LayoutHelper.createLinear(stars ? 16 : 15, stars ? 16 : 15, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));

        TextView value = new TextView(context);
        value.setTextSize(14);
        value.setTypeface(Typeface.DEFAULT_BOLD);
        value.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        value.setGravity(Gravity.CENTER_VERTICAL);
        pill.addView(value, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));

        TextView chevron = new TextView(context);
        chevron.setText("›");
        chevron.setTextSize(16);
        chevron.setAlpha(0.55f);
        chevron.setGravity(Gravity.CENTER);
        chevron.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText5));
        pill.addView(chevron, LayoutHelper.createLinear(12, LayoutHelper.MATCH_PARENT, Gravity.CENTER_VERTICAL, 2, 0, 0, 0));
        return value;
    }

    public void bind() {
        WalletController wc = WalletController.getInstance(currentAccount);
        gramValue.setText(wc.hasState() ? formatGramShort(wc.gramBalance) : "—");
        long stars = StarsController.getInstance(currentAccount).getBalance().amount;
        starsValue.setText(formatShort(stars));

        badges.animate().cancel();
        badges.setAlpha(0.01f);
        badges.setTranslationY(AndroidUtilities.dp(6));
        badges.animate()
                .alpha(1f)
                .translationY(0)
                .setDuration(220)
                .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                .start();
    }

    private static String formatGramShort(long nanoton) {
        return WalletController.formatGram(nanoton).replace(" GRAM", "");
    }

    private static String formatShort(long amount) {
        String text = String.format(Locale.US, "%,d", amount).replace(',', ' ');
        if (text.length() > 7) {
            double k = amount / 1000.0;
            text = String.format(Locale.US, "%.1f", k).replace('.', ',') + "K";
        }
        return text;
    }

    private int getThemedColor(int key) {
        return Theme.getColor(key, resourcesProvider);
    }
}
