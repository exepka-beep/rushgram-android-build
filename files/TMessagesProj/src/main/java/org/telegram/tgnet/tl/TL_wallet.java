package org.telegram.tgnet.tl;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLMethod;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLParseException;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;

import java.util.ArrayList;

/**
 * Minimal Layer-230 wallet schema used by the RushGram money screen.
 *
 * <p>The pinned client is layer 229 and has no wallet.* classes. Only the
 * methods needed by the in-app wallet are declared here; request objects extend
 * {@link TLMethod} so they can be sent through the normal ConnectionsManager
 * path without touching the generated TLRPC.java.</p>
 */
public class TL_wallet {

    // ======================= wallet state =======================

    public static abstract class WalletState extends TLObject {

        public int flags;

        public static WalletState TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            WalletState result = null;
            switch (constructor) {
                case TL_walletState.constructor:
                    result = new TL_walletState();
                    break;
                case TL_walletStateEmpty.constructor:
                    result = new TL_walletStateEmpty();
                    break;
            }
            return TLdeserialize(WalletState.class, result, stream, constructor, exception);
        }
    }

    public static class TL_walletStateEmpty extends WalletState {
        public static final int constructor = 0x9cb9b2ec;

        public boolean creating;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            creating = hasFlag(flags, FLAG_0);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            int flags = 0;
            flags = setFlag(flags, FLAG_0, creating);
            stream.writeInt32(flags);
        }
    }

    public static class TL_walletState extends WalletState {
        public static final int constructor = 0x95c5346b;

        public boolean backup_enabled;
        public boolean can_export_phrase;
        public boolean can_enable_backup;
        public String address;
        public byte[] public_key;
        public long balance;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            backup_enabled = hasFlag(flags, FLAG_0);
            can_export_phrase = hasFlag(flags, FLAG_1);
            can_enable_backup = hasFlag(flags, FLAG_2);
            address = stream.readString(exception);
            public_key = stream.readByteArray(exception);
            balance = stream.readInt64(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            int flags = 0;
            flags = setFlag(flags, FLAG_0, backup_enabled);
            flags = setFlag(flags, FLAG_1, can_export_phrase);
            flags = setFlag(flags, FLAG_2, can_enable_backup);
            stream.writeInt32(flags);
            stream.writeString(address);
            stream.writeByteArray(public_key);
            stream.writeInt64(balance);
        }
    }

    // ======================= transactions =======================

    public static abstract class WalletTransactionPeer extends TLObject {
        public int flags;

        public static WalletTransactionPeer TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            WalletTransactionPeer result = null;
            switch (constructor) {
                case TL_walletTransactionPeerUser.constructor:
                    result = new TL_walletTransactionPeerUser();
                    break;
                case TL_walletTransactionPeerAddress.constructor:
                    result = new TL_walletTransactionPeerAddress();
                    break;
                case TL_walletTransactionPeerOnramp.constructor:
                    result = new TL_walletTransactionPeerOnramp();
                    break;
                case TL_walletTransactionPeerUnsupported.constructor:
                    result = new TL_walletTransactionPeerUnsupported();
                    break;
            }
            return TLdeserialize(WalletTransactionPeer.class, result, stream, constructor, exception);
        }
    }

    public static class TL_walletTransactionPeerUser extends WalletTransactionPeer {
        public static final int constructor = 0xd4ea706d;

        public long user_id;
        public String address;
        public String domain;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            user_id = stream.readInt64(exception);
            address = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                domain = stream.readString(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            int flags = this.flags;
            flags = setFlag(flags, FLAG_0, domain != null);
            stream.writeInt32(flags);
            stream.writeInt64(user_id);
            stream.writeString(address);
            if (domain != null) {
                stream.writeString(domain);
            }
        }
    }

    public static class TL_walletTransactionPeerAddress extends WalletTransactionPeer {
        public static final int constructor = 0x062cc1bc;

        public String address;
        public String domain;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            address = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                domain = stream.readString(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            int flags = this.flags;
            flags = setFlag(flags, FLAG_0, domain != null);
            stream.writeInt32(flags);
            stream.writeString(address);
            if (domain != null) {
                stream.writeString(domain);
            }
        }
    }

    public static class TL_walletTransactionPeerOnramp extends WalletTransactionPeer {
        public static final int constructor = 0xe595186e;

        public String address;
        public String domain;
        public String provider_name;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            address = stream.readString(exception);
            if (hasFlag(flags, FLAG_0)) {
                domain = stream.readString(exception);
            }
            provider_name = stream.readString(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            int flags = this.flags;
            flags = setFlag(flags, FLAG_0, domain != null);
            stream.writeInt32(flags);
            stream.writeString(address);
            if (domain != null) {
                stream.writeString(domain);
            }
            stream.writeString(provider_name);
        }
    }

    public static class TL_walletTransactionPeerUnsupported extends WalletTransactionPeer {
        public static final int constructor = 0x728bed5a;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class WalletTransaction extends TLObject {
        public static final int constructor = 0x952dc143;

        public int flags;
        public boolean incoming;
        public boolean gasless;
        public boolean failed;
        public boolean key_change;
        public boolean comment_encrypted;
        public String id;
        public long amount;
        public long fee;
        public int date;
        public WalletTransactionPeer peer;
        public String comment;
        public String tx_hash;

        public static WalletTransaction TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            if (constructor != WalletTransaction.constructor) {
                TLParseException.doThrowOrLog(stream, "WalletTransaction", constructor, exception);
                return null;
            }
            WalletTransaction result = new WalletTransaction();
            result.readParams(stream, exception);
            return result;
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            incoming = hasFlag(flags, FLAG_0);
            gasless = hasFlag(flags, FLAG_1);
            failed = hasFlag(flags, FLAG_2);
            key_change = hasFlag(flags, FLAG_5);
            comment_encrypted = hasFlag(flags, FLAG_6);
            id = stream.readString(exception);
            amount = stream.readInt64(exception);
            fee = stream.readInt64(exception);
            date = stream.readInt32(exception);
            peer = WalletTransactionPeer.TLdeserialize(stream, stream.readInt32(exception), exception);
            if (hasFlag(flags, FLAG_3)) {
                comment = stream.readString(exception);
            }
            if (hasFlag(flags, FLAG_4)) {
                tx_hash = stream.readString(exception);
            }
            // Flag 7 (nft) is never produced by telesrv's internal ledger.
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            int flags = this.flags;
            flags = setFlag(flags, FLAG_0, incoming);
            flags = setFlag(flags, FLAG_1, gasless);
            flags = setFlag(flags, FLAG_2, failed);
            flags = setFlag(flags, FLAG_3, comment != null);
            flags = setFlag(flags, FLAG_4, tx_hash != null);
            flags = setFlag(flags, FLAG_5, key_change);
            flags = setFlag(flags, FLAG_6, comment_encrypted);
            stream.writeInt32(flags);
            stream.writeString(id);
            stream.writeInt64(amount);
            stream.writeInt64(fee);
            stream.writeInt32(date);
            peer.serializeToStream(stream);
            if (comment != null) {
                stream.writeString(comment);
            }
            if (tx_hash != null) {
                stream.writeString(tx_hash);
            }
        }
    }

    public static class Transactions extends TLObject {
        public static final int constructor = 0x4322d5a5;

        public int flags;
        public long balance;
        public ArrayList<WalletTransaction> transactions = new ArrayList<>();
        public String next_offset;
        public ArrayList<TLRPC.Chat> chats = new ArrayList<>();
        public ArrayList<TLRPC.User> users = new ArrayList<>();

        public static Transactions TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            if (constructor != Transactions.constructor) {
                TLParseException.doThrowOrLog(stream, "WalletTransactions", constructor, exception);
                return null;
            }
            Transactions result = new Transactions();
            result.readParams(stream, exception);
            return result;
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            balance = stream.readInt64(exception);
            transactions = Vector.deserialize(stream, WalletTransaction::TLdeserialize, exception);
            if (hasFlag(flags, FLAG_0)) {
                next_offset = stream.readString(exception);
            }
            chats = Vector.deserialize(stream, TLRPC.Chat::TLdeserialize, exception);
            users = Vector.deserialize(stream, TLRPC.User::TLdeserialize, exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            int flags = this.flags;
            flags = setFlag(flags, FLAG_0, next_offset != null);
            stream.writeInt32(flags);
            stream.writeInt64(balance);
            Vector.serialize(stream, transactions);
            if (next_offset != null) {
                stream.writeString(next_offset);
            }
            Vector.serialize(stream, chats);
            Vector.serialize(stream, users);
        }
    }

    // ======================= methods =======================

    public static class TL_wallet_getState extends TLMethod<WalletState> {
        public static final int constructor = 0xab83b33a;

        @Override
        public WalletState deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return WalletState.TLdeserialize(stream, constructor, exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
        }
    }

    public static class TL_wallet_getTransactions extends TLMethod<Transactions> {
        public static final int constructor = 0xa8830a83;

        public boolean inbound;
        public boolean outbound;
        public String offset;
        public int limit = 50;

        @Override
        public Transactions deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return Transactions.TLdeserialize(stream, constructor, exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            int flags = 0;
            flags = setFlag(flags, FLAG_0, inbound);
            flags = setFlag(flags, FLAG_1, outbound);
            stream.writeInt32(flags);
            stream.writeString(offset == null ? "" : offset);
            stream.writeInt32(limit);
        }
    }

    public static class TL_wallet_sendTransfer extends TLMethod<TLRPC.Updates> {
        public static final int constructor = 0xd9e5d9e2;

        public byte[] data_normal;
        public TLRPC.InputUser user_id;
        public long random_id;

        @Override
        public TLRPC.Updates deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
            return TLRPC.Updates.TLdeserialize(stream, constructor, exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            // flags: no data_gasless
            stream.writeInt32(0);
            stream.writeByteArray(data_normal);
            user_id.serializeToStream(stream);
            stream.writeInt64(random_id);
        }
    }
}
