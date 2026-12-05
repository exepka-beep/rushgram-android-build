package org.telegram.ui.Wallet;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.Components.ViewPagerFixed;
import org.telegram.ui.ContactsActivity;
import org.telegram.ui.Stars.StarsController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/**
 * «Деньги» — the RushGram wallet.
 *
 * <p>Two swipeable cards, GRAM and STARS. Each card opens with a spring
 * animation, expands on tap, and each carries the real balance, quick
 * actions and a short ledger history.</p>
 */
public class WalletActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {

    public static final int PAGE_GRAM = 0;
    public static final int PAGE_STARS = 1;

    private static final int GRAM_TOP = 0xFF3AA0FF;
    private static final int GRAM_BOTTOM = 0xFF0A5BD8;
    private static final int STAR_TOP = 0xFFF7C458;
    private static final int STAR_BOTTOM = 0xFFE07A12;

    private ViewPagerFixed pager;
    private ViewPagerFixed.TabsView tabsView;
    private final ArrayList<WalletPage> pages = new ArrayList<>();
    private WalletController controller;
    private int initialPage;

    public WalletActivity() {
        super();
    }

    public WalletActivity(Bundle args) {
        super(args);
    }

    @Override
    public boolean onFragmentCreate() {
        controller = WalletController.getInstance(currentAccount);
        if (arguments != null) {
            initialPage = arguments.getInt("page", PAGE_GRAM);
        }
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.starBalanceUpdated);
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.starTransactionsLoaded);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.starBalanceUpdated);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.starTransactionsLoaded);
        super.onFragmentDestroy();
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle("Деньги");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));

        pager = new ViewPagerFixed(context, resourceProvider) {
            @Override
            protected void onTabPageSelected(int position) {
                super.onTabPageSelected(position);
                WalletPage page = pageAt(position);
                if (page != null) {
                    page.playOpenAnimation(true);
                }
            }
        };
        pager.setAdapter(new ViewPagerFixed.Adapter() {
            @Override
            public int getItemCount() {
                return 2;
            }

            @Override
            public int getItemViewType(int position) {
                return position;
            }

            @Override
            public CharSequence getItemTitle(int position) {
                return position == PAGE_GRAM ? "GRAM" : "STARS";
            }

            @Override
            public View createView(int viewType) {
                WalletPage page = new WalletPage(context, viewType == PAGE_GRAM ? PAGE_GRAM : PAGE_STARS);
                pages.add(page);
                return page;
            }

            @Override
            public void bindView(View view, int position, int viewType) {
                if (view instanceof WalletPage) {
                    ((WalletPage) view).bind();
                }
            }
        });

        tabsView = pager.createTabsView(true, 2);
        tabsView.setBackgroundColor(getThemedColor(Theme.key_actionBarDefault));
        tabsView.setColors(
                Theme.key_actionBarDefault,
                Theme.key_actionBarDefaultTitle,
                Theme.key_actionBarDefaultSubtitle,
                Theme.key_actionBarDefaultSelector,
                Theme.key_actionBarDefault
        );
        root.addView(tabsView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 44, Gravity.TOP | Gravity.FILL_HORIZONTAL));
        root.addView(pager, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL, 0, 44, 0, 0));

        if (initialPage != PAGE_GRAM) {
            pager.setPosition(initialPage);
        }

        loadAll();
        return fragmentView = root;
    }

    private WalletPage pageAt(int position) {
        for (int i = 0; i < pages.size(); i++) {
            if (pages.get(i).type == position) {
                return pages.get(i);
            }
        }
        return null;
    }

    private void loadAll() {
        controller.loadState(this::refresh);
        controller.loadTransactions(this::refresh);
        StarsController.getInstance(currentAccount).getBalance(() -> AndroidUtilities.runOnUIThread(this::refresh));
        StarsController.getInstance(currentAccount).preloadTransactions();
    }

    private void refresh() {
        for (int i = 0; i < pages.size(); i++) {
            pages.get(i).bind();
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.starBalanceUpdated || id == NotificationCenter.starTransactionsLoaded) {
            refresh();
        }
    }

    private void pickRecipient(boolean stars) {
        Bundle args = new Bundle();
        args.putBoolean("onlyUsers", true);
        args.putBoolean("allowBots", false);
        args.putBoolean("allowSelf", false);
        args.putBoolean("needPhonebook", true);
        args.putBoolean("destroyAfterSelect", true);
        args.putBoolean("returnAsResult", true);
        args.putBoolean("needFinishFragment", true);
        ContactsActivity contacts = new ContactsActivity(args);
        contacts.setDelegate((user, param, activity) -> {
            if (user != null) {
                showTransferSheet(user, stars);
            }
        });
        presentFragment(contacts);
    }

    private void showTransferSheet(TLRPC.User user, boolean stars) {
        if (user == null || getContext() == null) {
            return;
        }
        final Context context = getContext();
        final BottomSheet.Builder builder = new BottomSheet.Builder(context, true, resourceProvider);
        final BottomSheet[] sheet = new BottomSheet[1];

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(18), AndroidUtilities.dp(20), AndroidUtilities.dp(16));

        TextView title = new TextView(context);
        title.setText(stars ? "Отправить Stars" : "Отправить GRAM");
        title.setTextSize(20);
        title.setTypeface(AndroidUtilities.bold());
        title.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        content.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));

        TextView subtitle = new TextView(context);
        subtitle.setText("Получатель: " + UserObject.getUserName(user));
        subtitle.setTextSize(14);
        subtitle.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        content.addView(subtitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        final EditText amountInput = new EditText(context);
        amountInput.setHint(stars ? "Количество Stars" : "Сумма в GRAM");
        amountInput.setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteHintText));
        amountInput.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        amountInput.setTextSize(17);
        amountInput.setSingleLine(true);
        amountInput.setFocusableInTouchMode(true);
        amountInput.setInputType(stars
                ? InputType.TYPE_CLASS_NUMBER
                : InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amountInput.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(12), getThemedColor(Theme.key_windowBackgroundWhite)));
        amountInput.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        content.addView(amountInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        final EditText commentInput = new EditText(context);
        commentInput.setHint("Комментарий (необязательно)");
        commentInput.setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteHintText));
        commentInput.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        commentInput.setTextSize(15);
        commentInput.setSingleLine(true);
        commentInput.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(12), getThemedColor(Theme.key_windowBackgroundWhite)));
        commentInput.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        content.addView(commentInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        TextView balanceView = new TextView(context);
        balanceView.setTextSize(14);
        balanceView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        content.addView(balanceView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        final TextView errorView = new TextView(context);
        errorView.setTextSize(13);
        errorView.setTextColor(getThemedColor(Theme.key_text_RedRegular));
        errorView.setVisibility(View.GONE);
        content.addView(errorView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        final TextView sendButton = new TextView(context);
        sendButton.setText(stars ? "Отправить Stars" : "Отправить GRAM");
        sendButton.setGravity(Gravity.CENTER);
        sendButton.setTextSize(16);
        sendButton.setTypeface(AndroidUtilities.bold());
        sendButton.setTextColor(0xFFFFFFFF);
        sendButton.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(12), getThemedColor(Theme.key_featuredStickers_addButton)));
        sendButton.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14));
        ScaleStateListAnimator.apply(sendButton, 0.02f, 1.2f);
        content.addView(sendButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        final long availableStars = StarsController.getInstance(currentAccount).getBalance().amount;
        final long availableGram = controller.gramBalance;
        balanceView.setText(stars
                ? "Баланс: " + WalletController.formatStars(availableStars)
                : "Баланс: " + WalletController.formatGram(availableGram));

        amountInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                errorView.setVisibility(View.GONE);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        sendButton.setOnClickListener(v -> {
            String raw = amountInput.getText().toString().trim();
            if (TextUtils.isEmpty(raw)) {
                showSheetError(errorView, "Введите сумму");
                return;
            }
            long amount;
            if (stars) {
                try {
                    amount = Long.parseLong(raw);
                } catch (NumberFormatException e) {
                    showSheetError(errorView, "Введите целое число Stars");
                    return;
                }
                if (amount <= 0 || amount > availableStars) {
                    showSheetError(errorView, "Недостаточно Stars");
                    return;
                }
            } else {
                BigDecimal value;
                try {
                    value = new BigDecimal(raw.replace(',', '.'));
                } catch (NumberFormatException e) {
                    showSheetError(errorView, "Введите корректную сумму");
                    return;
                }
                if (value.signum() <= 0) {
                    showSheetError(errorView, "Введите сумму больше нуля");
                    return;
                }
                try {
                    amount = value.multiply(BigDecimal.valueOf(WalletController.NANO_PER_GRAM)).setScale(0, RoundingMode.DOWN).longValueExact();
                } catch (ArithmeticException e) {
                    showSheetError(errorView, "Слишком большая сумма");
                    return;
                }
                if (amount <= 0) {
                    showSheetError(errorView, "Минимальная сумма — 0,000000001 GRAM");
                    return;
                }
                if (amount > availableGram) {
                    showSheetError(errorView, "Недостаточно GRAM");
                    return;
                }
            }
            String comment = commentInput.getText().toString().trim();
            sendButton.setEnabled(false);
            sendButton.setAlpha(0.5f);
            final long finalAmount = amount;
            WalletController.TransferCallback callback = new WalletController.TransferCallback() {
                @Override
                public void onSuccess() {
                    if (sheet[0] != null) {
                        sheet[0].dismiss();
                    }
                    Toast.makeText(context, "Перевод отправлен", Toast.LENGTH_SHORT).show();
                    loadAll();
                }

                @Override
                public void onError(String message) {
                    sendButton.setEnabled(true);
                    sendButton.setAlpha(1f);
                    showSheetError(errorView, message);
                }
            };
            if (stars) {
                controller.sendStars(user.id, finalAmount, comment, callback);
            } else {
                controller.sendGram(user.id, finalAmount, comment, callback);
            }
        });

        builder.setCustomView(content);
        sheet[0] = builder.create();
        sheet[0].useBackgroundTopPadding = false;
        sheet[0].setFocusable(true);
        sheet[0].show();
        // The sheet is a separate window: request the field only after the
        // window is attached, otherwise the IME has nothing to bind to and the
        // keyboard never opens.
        amountInput.post(() -> {
            amountInput.requestFocus();
            AndroidUtilities.showKeyboard(amountInput);
        });
        sheet[0].setOnShowListener(d -> amountInput.postDelayed(() -> {
            amountInput.requestFocus();
            AndroidUtilities.showKeyboard(amountInput);
        }, 220));
    }

    private static void showSheetError(TextView view, String text) {
        view.setText(text);
        view.setVisibility(View.VISIBLE);
    }

    private static Typeface medium() {
        return AndroidUtilities.getTypeface("fonts/rmedium.ttf");
    }

    private class WalletPage extends ScrollView {

        final int type;
        private final LinearLayout content;
        private FrameLayout card;
        private LinearLayout cardDetails;
        private boolean expanded;
        private boolean animationPlayed;

        WalletPage(Context context, int type) {
            super(context);
            this.type = type;
            setFillViewport(true);
            setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
            setClipToPadding(false);
            setPadding(0, 0, 0, AndroidUtilities.dp(20));

            content = new LinearLayout(context);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(20));
            addView(content, new ScrollView.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        void bind() {
            content.removeAllViews();
            Context context = getContext();

            cardDetails = null;
            expanded = false;

            card = makeCard(context);
            ScaleStateListAnimator.apply(card, 0.015f, 1.15f);
            card.setOnClickListener(v -> toggleCard());
            content.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 190, 0, 0, 0, 16));

            LinearLayout actions = new LinearLayout(context);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setGravity(Gravity.CENTER_VERTICAL);
            content.addView(actions, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 18));

            if (type == PAGE_GRAM) {
                actions.addView(makeAction(context, R.drawable.settings_gram_24, "Пополнить", v ->
                        Toast.makeText(context, "Пополнение скоро", Toast.LENGTH_SHORT).show()), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER, 0, 0, 4, 0));
                actions.addView(makeAction(context, R.drawable.send_plane_24, "Отправить", v -> pickRecipient(false)), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER, 4, 0, 0, 0));
            } else {
                actions.addView(makeAction(context, R.drawable.settings_stars, "Отправить Stars", v -> pickRecipient(true)), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER, 0, 0, 0, 0));
            }

            TextView section = new TextView(context);
            section.setText("Транзакции");
            section.setTextSize(13);
            section.setTypeface(medium());
            section.setTextColor(type == PAGE_GRAM ? GRAM_TOP : 0xFFE07A12);
            content.addView(section, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 10));

            if (type == PAGE_GRAM) {
                bindGramHistory(context);
            } else {
                bindStarsHistory(context);
            }

            if (!animationPlayed) {
                animationPlayed = true;
                playOpenAnimation(false);
            }
        }

        void playOpenAnimation(boolean fromSwipe) {
            if (card == null) {
                return;
            }
            card.animate().cancel();
            if (fromSwipe) {
                card.setScaleX(0.94f);
                card.setScaleY(0.94f);
                card.setAlpha(0.4f);
                card.setTranslationY(AndroidUtilities.dp(10));
                card.animate()
                        .scaleX(1f).scaleY(1f)
                        .alpha(1f)
                        .translationY(0)
                        .setDuration(320)
                        .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                        .start();
            } else {
                card.setScaleX(0.9f);
                card.setScaleY(0.9f);
                card.setAlpha(0f);
                card.setTranslationY(AndroidUtilities.dp(26));
                card.animate()
                        .scaleX(1f).scaleY(1f)
                        .alpha(1f)
                        .translationY(0)
                        .setInterpolator(new OvershootInterpolator(0.9f))
                        .setDuration(420)
                        .start();
                content.setAlpha(0f);
                content.setTranslationY(AndroidUtilities.dp(18));
                content.animate()
                        .alpha(1f)
                        .translationY(0)
                        .setDuration(300)
                        .setStartDelay(60)
                        .setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                        .start();
            }
        }

        private void toggleCard() {
            if (cardDetails == null) {
                return;
            }
            expanded = !expanded;
            final int from = card.getLayoutParams().height == LayoutHelper.WRAP_CONTENT
                    ? card.getMeasuredHeight() : card.getLayoutParams().height;
            final int to = expanded ? AndroidUtilities.dp(300) : AndroidUtilities.dp(190);

            cardDetails.animate().cancel();
            cardDetails.animate()
                    .alpha(expanded ? 1f : 0f)
                    .translationY(expanded ? 0 : AndroidUtilities.dp(8))
                    .setDuration(expanded ? 240 : 140)
                    .start();

            ValueAnimator animator = ValueAnimator.ofInt(from, to);
            animator.setDuration(320);
            animator.setInterpolator(expanded ? CubicBezierInterpolator.EASE_OUT_QUINT : CubicBezierInterpolator.EASE_BOTH);
            animator.addUpdateListener(a -> {
                ViewGroup.LayoutParams lp = card.getLayoutParams();
                lp.height = (int) a.getAnimatedValue();
                card.setLayoutParams(lp);
            });
            animator.start();
        }

        private View makeCard(Context context) {
            FrameLayout card = new FrameLayout(context);
            GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, type == PAGE_GRAM
                    ? new int[]{GRAM_TOP, GRAM_BOTTOM}
                    : new int[]{STAR_TOP, STAR_BOTTOM});
            bg.setCornerRadius(AndroidUtilities.dp(20));
            card.setBackground(bg);
            card.setClipToOutline(false);

            ImageView watermark = new ImageView(context);
            watermark.setImageResource(type == PAGE_GRAM ? R.drawable.settings_gram_24 : R.drawable.settings_stars);
            watermark.setColorFilter(0x22FFFFFF);
            watermark.setScaleX(6f);
            watermark.setScaleY(6f);
            watermark.setTranslationX(AndroidUtilities.dp(120));
            watermark.setTranslationY(AndroidUtilities.dp(40));
            card.addView(watermark, LayoutHelper.createFrame(24, 24, Gravity.RIGHT | Gravity.TOP, 0, 10, 8, 0));

            TextView asset = new TextView(context);
            asset.setText(type == PAGE_GRAM ? "GRAM" : "STARS");
            asset.setTextSize(13);
            asset.setTypeface(medium());
            asset.setTextColor(0xCCFFFFFF);
            card.addView(asset, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 20, 20, 0, 0));

            TextView balance = new TextView(context);
            if (type == PAGE_GRAM) {
                balance.setText(controller.hasState() ? WalletController.formatGram(controller.gramBalance) : "0,00 GRAM");
            } else {
                balance.setText(WalletController.formatStars(StarsController.getInstance(currentAccount).getBalance().amount));
            }
            balance.setTextSize(28);
            balance.setTypeface(medium());
            balance.setTextColor(0xFFFFFFFF);
            card.addView(balance, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 20, 54, 0, 0));

            TextView subtitle = new TextView(context);
            if (type == PAGE_GRAM) {
                String address = controller.walletState != null && !TextUtils.isEmpty(controller.walletState.address)
                        ? controller.walletState.address : "Внутренний кошелёк RushGram";
                subtitle.setText(address);
            } else {
                subtitle.setText("Звёзды RushGram");
            }
            subtitle.setTextSize(13);
            subtitle.setTextColor(0x99FFFFFF);
            subtitle.setSingleLine(true);
            subtitle.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            card.addView(subtitle, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 20, 100, 20, 0));

            TextView hint = new TextView(context);
            hint.setText(type == PAGE_GRAM ? "Переводы внутри RushGram" : "Отправляйте звёзды друзьям");
            hint.setTextSize(12);
            hint.setTextColor(0x88FFFFFF);
            card.addView(hint, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.BOTTOM, 20, 0, 20, 18));

            LinearLayout details = new LinearLayout(context);
            details.setOrientation(LinearLayout.VERTICAL);
            details.setAlpha(0f);
            details.setTranslationY(AndroidUtilities.dp(8));

            View divider = new View(context);
            divider.setBackgroundColor(0x33FFFFFF);
            details.addView(divider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 0, 16, 0, 14));

            TextView detailTitle = new TextView(context);
            detailTitle.setText(type == PAGE_GRAM ? "Открытый баланс в сети RushGram" : "Звёзды для подарков и переводов");
            detailTitle.setTextSize(13);
            detailTitle.setTextColor(0xCCFFFFFF);
            details.addView(detailTitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

            TextView detailAction = new TextView(context);
            detailAction.setText(type == PAGE_GRAM ? "Отправить GRAM" : "Отправить Stars");
            detailAction.setTextSize(14);
            detailAction.setTypeface(medium());
            detailAction.setTextColor(0xFFFFFFFF);
            GradientDrawable btn = new GradientDrawable();
            btn.setColor(0x33FFFFFF);
            btn.setCornerRadius(AndroidUtilities.dp(10));
            detailAction.setBackground(btn);
            detailAction.setGravity(Gravity.CENTER);
            detailAction.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
            ScaleStateListAnimator.apply(detailAction, 0.02f, 1.2f);
            detailAction.setOnClickListener(v -> pickRecipient(type == PAGE_STARS));
            details.addView(detailAction, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            card.addView(details, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 20, 190, 20, 0));
            cardDetails = details;

            return card;
        }

        private View makeAction(Context context, int icon, String label, View.OnClickListener listener) {
            LinearLayout button = new LinearLayout(context);
            button.setOrientation(LinearLayout.VERTICAL);
            button.setGravity(Gravity.CENTER_HORIZONTAL);
            button.setPadding(0, AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12));
            button.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14), getThemedColor(Theme.key_windowBackgroundWhite)));
            ScaleStateListAnimator.apply(button, 0.03f, 1.2f);
            button.setOnClickListener(listener);

            ImageView image = new ImageView(context);
            image.setImageResource(icon);
            image.setColorFilter(type == PAGE_GRAM ? GRAM_TOP : 0xFFE07A12);
            button.addView(image, LayoutHelper.createLinear(24, 24, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 8));

            TextView text = new TextView(context);
            text.setText(label);
            text.setTextSize(12);
            text.setTypeface(medium());
            text.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            button.addView(text, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
            return button;
        }

        private void bindGramHistory(Context context) {
            TL_wallet.Transactions txs = controller.transactions;
            if (txs == null || txs.transactions.isEmpty()) {
                content.addView(makeEmpty(context, "Пока нет переводов GRAM"));
                return;
            }
            for (TL_wallet.WalletTransaction tx : txs.transactions) {
                String name = "Перевод";
                if (tx.peer instanceof TL_wallet.TL_walletTransactionPeerUser) {
                    TLRPC.User user = MessagesController.getInstance(currentAccount).getUser(((TL_wallet.TL_walletTransactionPeerUser) tx.peer).user_id);
                    if (user != null) {
                        name = UserObject.getUserName(user);
                    } else if (!TextUtils.isEmpty(((TL_wallet.TL_walletTransactionPeerUser) tx.peer).address)) {
                        name = ((TL_wallet.TL_walletTransactionPeerUser) tx.peer).address;
                    }
                } else if (tx.peer instanceof TL_wallet.TL_walletTransactionPeerAddress) {
                    name = ((TL_wallet.TL_walletTransactionPeerAddress) tx.peer).address;
                }
                String amount = (tx.amount > 0 ? "+" : "−") + WalletController.formatGram(Math.abs(tx.amount));
                content.addView(makeTransaction(context, name,
                        tx.incoming ? "Входящий перевод" : "Исходящий перевод",
                        tx.comment != null ? tx.comment : formatDate(tx.date),
                        amount, tx.amount > 0, type));
            }
        }

        private void bindStarsHistory(Context context) {
            StarsController sc = StarsController.getInstance(currentAccount);
            ArrayList<TL_stars.StarsTransaction> list = sc.transactions[StarsController.ALL_TRANSACTIONS];
            if (list.isEmpty()) {
                content.addView(makeEmpty(context, "Пока нет операций со Stars"));
                return;
            }
            int shown = 0;
            for (TL_stars.StarsTransaction tx : list) {
                if (shown++ >= 40) {
                    break;
                }
                String name = tx.title;
                if (TextUtils.isEmpty(name)) {
                    name = tx.amount.amount > 0 ? "Входящие Stars" : "Исходящие Stars";
                }
                String desc = !TextUtils.isEmpty(tx.description) ? tx.description : formatDate(tx.date);
                String amount = (tx.amount.amount > 0 ? "+" : "−") + WalletController.formatStars(Math.abs(tx.amount.amount));
                content.addView(makeTransaction(context, name, desc, formatDate(tx.date), amount, tx.amount.amount > 0, type));
            }
        }
    }

    private View makeEmpty(Context context, String text) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(14);
        view.setGravity(Gravity.CENTER);
        view.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        view.setPadding(0, AndroidUtilities.dp(40), 0, AndroidUtilities.dp(40));
        return view;
    }

    private View makeTransaction(Context context, String name, String desc, String time, String amount, boolean incoming, int type) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        row.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14), getThemedColor(Theme.key_windowBackgroundWhite)));

        FrameLayout avatarBox = new FrameLayout(context);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(type == PAGE_GRAM ? 0xFFE8F1FF : 0xFFFFF3DE);
        avatarBox.setBackground(circle);
        TextView sign = new TextView(context);
        sign.setText(incoming ? "+" : "−");
        sign.setTextSize(18);
        sign.setTypeface(medium());
        sign.setTextColor(type == PAGE_GRAM ? GRAM_TOP : 0xFFE07A12);
        sign.setGravity(Gravity.CENTER);
        avatarBox.addView(sign, LayoutHelper.createFrame(40, 40, Gravity.CENTER));
        row.addView(avatarBox, LayoutHelper.createLinear(40, 40, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView nameView = new TextView(context);
        nameView.setText(name);
        nameView.setTextSize(15);
        nameView.setSingleLine(true);
        nameView.setEllipsize(TextUtils.TruncateAt.END);
        nameView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        texts.addView(nameView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextView descView = new TextView(context);
        descView.setText(desc);
        descView.setTextSize(13);
        descView.setSingleLine(true);
        descView.setEllipsize(TextUtils.TruncateAt.END);
        descView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        texts.addView(descView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        TextView timeView = new TextView(context);
        timeView.setText(time);
        timeView.setTextSize(12);
        timeView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        texts.addView(timeView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        row.addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));

        TextView amountView = new TextView(context);
        amountView.setText(amount);
        amountView.setTextSize(14);
        amountView.setTypeface(medium());
        amountView.setGravity(Gravity.RIGHT);
        amountView.setTextColor(incoming ? 0xFF34A853 : getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        row.addView(amountView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 8, 0, 0, 0));

        LinearLayout wrapper = new LinearLayout(context);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        wrapper.setPadding(0, 0, 0, AndroidUtilities.dp(8));
        return wrapper;
    }

    private static String formatDate(int unix) {
        if (unix <= 0) {
            return "";
        }
        SimpleDateFormat fmt = new SimpleDateFormat("d MMM, HH:mm", new Locale("ru"));
        return fmt.format(new Date(unix * 1000L));
    }
}
