package org.telegram.ui.Wallet;

import android.util.Base64;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.ui.Stars.StarsController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Locale;

/**
 * State and RPC bridge for the RushGram wallet.
 *
 * <p>Gram lives in telesrv's nanoton ledger ({@code wallet.getState} /
 * {@code wallet.getTransactions}); Stars are read from the regular
 * {@code payments.getStarsStatus} controller. Both transfers use the same
 * {@code wallet.sendTransfer} method, with the asset selected by the JSON
 * envelope.</p>
 */
public class WalletController {

    public static final long NANO_PER_GRAM = 1_000_000_000L;

    private static final Object[] lockObjects = new Object[16];
    private static final WalletController[] instances = new WalletController[16];

    static {
        for (int i = 0; i < lockObjects.length; i++) {
            lockObjects[i] = new Object();
        }
    }

    public static WalletController getInstance(int account) {
        if (account < 0 || account >= instances.length) {
            account = 0;
        }
        WalletController local = instances[account];
        if (local == null) {
            synchronized (lockObjects[account]) {
                local = instances[account];
                if (local == null) {
                    instances[account] = local = new WalletController(account);
                }
            }
        }
        return local;
    }

    public interface LoadCallback {
        void onLoaded();
    }

    public interface TransferCallback {
        void onSuccess();

        void onError(String message);
    }

    private final int currentAccount;
    private final SecureRandom random = new SecureRandom();

    public TL_wallet.TL_walletState walletState;
    public TL_wallet.Transactions transactions;
    public long gramBalance;
    public boolean stateLoading;
    public boolean transactionsLoading;
    private boolean stateLoaded;

    private WalletController(int account) {
        currentAccount = account;
    }

    public boolean hasState() {
        return walletState != null;
    }

    public String getGramBalanceText() {
        if (!stateLoaded) {
            return "";
        }
        return formatGram(gramBalance);
    }

    public static String formatGram(long nanoton) {
        BigDecimal value = BigDecimal.valueOf(nanoton).divide(BigDecimal.valueOf(NANO_PER_GRAM), 3, RoundingMode.DOWN);
        value = value.stripTrailingZeros();
        if (value.scale() < 2) {
            value = value.setScale(2, RoundingMode.DOWN);
        }
        String text = value.toPlainString().replace('.', ',');
        return text + " GRAM";
    }

    public static String formatStars(long amount) {
        return String.format(Locale.US, "%,d", amount).replace(',', ' ') + " STARS";
    }

    public void loadState(LoadCallback callback) {
        loadState(callback, 0);
    }

    private void loadState(LoadCallback callback, int attempt) {
        if (stateLoading) {
            if (callback != null) {
                callback.onLoaded();
            }
            return;
        }
        stateLoading = true;
        TL_wallet.TL_wallet_getState req = new TL_wallet.TL_wallet_getState();
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            stateLoading = false;
            if (response instanceof TL_wallet.TL_walletState) {
                walletState = (TL_wallet.TL_walletState) response;
                gramBalance = walletState.balance;
                stateLoaded = true;
            } else if (response instanceof TL_wallet.TL_walletStateEmpty) {
                stateLoaded = true;
                if (walletState == null) {
                    gramBalance = 0;
                }
            } else if (error != null && attempt < 2) {
                // The first request on a fresh connection can be wrapped in the
                // session's layer-229 init envelope; retry once the connection is
                // already initialised, when the request goes out naked.
                AndroidUtilities.runOnUIThread(() -> loadState(callback, attempt + 1), 900);
                return;
            }
            if (callback != null) {
                callback.onLoaded();
            }
            NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.starBalanceUpdated);
        }));
    }

    public void loadTransactions(LoadCallback callback) {
        loadTransactions(callback, 0);
    }

    private void loadTransactions(LoadCallback callback, int attempt) {
        if (transactionsLoading) {
            if (callback != null) {
                callback.onLoaded();
            }
            return;
        }
        transactionsLoading = true;
        TL_wallet.TL_wallet_getTransactions req = new TL_wallet.TL_wallet_getTransactions();
        req.limit = 50;
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            transactionsLoading = false;
            if (response instanceof TL_wallet.Transactions) {
                transactions = (TL_wallet.Transactions) response;
                if (transactions.balance > 0) {
                    gramBalance = transactions.balance;
                    stateLoaded = true;
                }
            } else if (error != null && attempt < 2) {
                AndroidUtilities.runOnUIThread(() -> loadTransactions(callback, attempt + 1), 900);
                return;
            }
            if (callback != null) {
                callback.onLoaded();
            }
            NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.starTransactionsLoaded);
        }));
    }

    public void sendGram(long userId, long amountNanoton, String comment, TransferCallback callback) {
        sendTransfer(userId, false, amountNanoton, comment, callback);
    }

    public void sendStars(long userId, long amountStars, String comment, TransferCallback callback) {
        sendTransfer(userId, true, amountStars, comment, callback);
    }

    private void sendTransfer(long userId, boolean stars, long amount, String comment, TransferCallback callback) {
        TLRPC.InputUser inputUser = MessagesController.getInstance(currentAccount).getInputUser(userId);
        if (inputUser == null) {
            if (callback != null) {
                callback.onError("Пользователь не найден");
            }
            return;
        }
        long randomId = random.nextLong();
        if (randomId == 0) {
            randomId = 1;
        }
        byte[] secret = new byte[32];
        random.nextBytes(secret);
        byte[] body;
        try {
            JSONObject json = new JSONObject();
            json.put("version", 1);
            json.put("recipient_user_id", userId);
            json.put("random_id", randomId);
            if (stars) {
                json.put("asset", "stars");
                json.put("amount_stars", amount);
            } else {
                json.put("amount_nanoton", amount);
            }
            if (comment != null && !comment.isEmpty()) {
                json.put("comment", comment);
            }
            json.put("tmp_password", Base64.encodeToString(secret, Base64.NO_WRAP));
            body = json.toString().getBytes(StandardCharsets.UTF_8);
        } catch (Exception e) {
            if (callback != null) {
                callback.onError("Не удалось подготовить перевод");
            }
            return;
        }

        TL_wallet.TL_wallet_sendTransfer req = new TL_wallet.TL_wallet_sendTransfer();
        req.data_normal = body;
        req.user_id = inputUser;
        req.random_id = randomId;
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (error != null) {
                if (callback != null) {
                    callback.onError(describeError(error.text));
                }
                return;
            }
            if (stars) {
                StarsController sc = StarsController.getInstance(currentAccount);
                sc.invalidateBalance();
                sc.invalidateTransactions(true);
            } else {
                loadState(null);
                loadTransactions(null);
            }
            NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.starBalanceUpdated);
            if (callback != null) {
                callback.onSuccess();
            }
        }));
    }

    public static String describeError(String code) {
        if (code == null) {
            return "Не удалось выполнить перевод";
        }
        switch (code) {
            case "BALANCE_TOO_LOW":
                return "Недостаточно средств";
            case "WALLET_TRANSFER_DISABLED":
                return "Переводы временно отключены";
            case "WALLET_UNAVAILABLE":
                return "Кошелёк недоступен";
            case "TMP_PASSWORD_INVALID":
                return "Не удалось подтвердить перевод";
            case "RANDOM_ID_DUPLICATE":
                return "Этот перевод уже был отправлен";
            case "USER_IS_BLOCKED":
                return "Получатель заблокировал вас";
            case "USER_ID_INVALID":
                return "Получатель не найден";
            case "INPUT_REQUEST_INVALID":
                return "Некорректные данные перевода";
            default:
                if (code.startsWith("FLOOD_WAIT_")) {
                    return "Слишком много запросов, попробуйте позже";
                }
                return "Ошибка: " + code;
        }
    }
}
