package rikka.shizuku;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.ParcelFileDescriptor;

/** Optional extension; a zero capability mask or null session selects the client's classic path. */
public final class ShizukuDelegation {
    public static final int GET_MAIN_USER_ID = 1, FILE_STAT = 2, FILE_READ = 4,
            FILE_MKDIR = 8, FILE_COPY = 16, FILE_REPLACE_ATOMIC = 32, FILE_LIST = 64;
    public static final String ROOT_APP_FONTS_0 = "app_fonts_0";
    private static final int TRANSACTION = 0x00e05301;
    private static final String CONTROL = "moe.shizuku.server.EmbeddedIntegration";
    private static final String SESSION = "moe.shizuku.server.UserServiceDelegatedOperations";
    private final IBinder binder;
    private final String token;
    private final int operations;
    private ShizukuDelegation(Bundle session) {
        binder = session.getBinder("binder"); token = session.getString("token");
        operations = session.getInt("operations");
    }
    public static int capabilities() throws RemoteException {
        IBinder backend = Shizuku.getBinder();
        if (backend == null) return 0;
        Parcel request = Parcel.obtain(), reply = Parcel.obtain();
        try {
            request.writeInterfaceToken(CONTROL); request.writeInt(1);
            if (!backend.transact(TRANSACTION, request, reply, 0)) return 0;
            reply.readException(); return reply.readInt();
        } finally { request.recycle(); reply.recycle(); }
    }
    public static String diagnostics() throws RemoteException {
        IBinder backend = Shizuku.getBinder();
        if (backend == null) return null;
        Parcel request = Parcel.obtain(), reply = Parcel.obtain();
        try {
            request.writeInterfaceToken(CONTROL); request.writeInt(2);
            if (!backend.transact(TRANSACTION, request, reply, 0)) return null;
            reply.readException(); return reply.readString();
        } finally { request.recycle(); reply.recycle(); }
    }
    // The delegated UserService context deliberately exposes this SDK-specific service.
    @SuppressLint("WrongConstant")
    public static ShizukuDelegation from(Context context) {
        Object value = context.getSystemService("shizuku.delegated_operations");
        if (!(value instanceof Bundle)) return null;
        Bundle b = (Bundle) value;
        return b.getBinder("binder") == null || b.getString("token") == null ? null : new ShizukuDelegation(b);
    }
    public boolean supports(int operation) { return operation > 0 && (operation & ~127) == 0 && (operations & operation) == operation; }
    private Parcel request(int operation) {
        if (!supports(operation)) throw new SecurityException("Operation not granted");
        Parcel p = Parcel.obtain(); p.writeInterfaceToken(SESSION); p.writeString(token); return p;
    }
    private void transact(int operation, Parcel request, Parcel reply) throws RemoteException {
        if (!binder.transact(operation, request, reply, 0)) throw new UnsupportedOperationException("Delegation session unavailable");
        reply.readException(); // A failed or uncertain operation is never replayed by this API.
    }
    public int getMainUserId() throws RemoteException {
        Parcel p = request(GET_MAIN_USER_ID), r = Parcel.obtain();
        try { transact(GET_MAIN_USER_ID, p, r); return r.readInt(); } finally { p.recycle(); r.recycle(); }
    }
    public Bundle stat(int root, String relative) throws RemoteException {
        Parcel p = request(FILE_STAT), r = Parcel.obtain();
        try { p.writeInt(root); p.writeString(relative); transact(FILE_STAT, p, r); return r.readBundle(); }
        finally { p.recycle(); r.recycle(); }
    }
    public byte[] read(int root, String relative, int limit) throws RemoteException {
        Parcel p = request(FILE_READ), r = Parcel.obtain();
        try { p.writeInt(root); p.writeString(relative); p.writeInt(limit); transact(FILE_READ, p, r); return r.createByteArray(); }
        finally { p.recycle(); r.recycle(); }
    }
    public String[] list(int root, String relative) throws RemoteException {
        Parcel p = request(FILE_LIST), r = Parcel.obtain();
        try { p.writeInt(root); p.writeString(relative); transact(FILE_LIST, p, r); return r.createStringArray(); }
        finally { p.recycle(); r.recycle(); }
    }
    public Bundle mkdir(int root, String relative) throws RemoteException {
        Parcel p = request(FILE_MKDIR), r = Parcel.obtain();
        try { p.writeInt(root); p.writeString(relative); transact(FILE_MKDIR, p, r); return r.readBundle(); }
        finally { p.recycle(); r.recycle(); }
    }
    /** Both source READ and destination COPY must be granted. Destination publication is atomic. */
    public Bundle copy(int sourceRoot, String source, int destinationRoot, String destination) throws RemoteException {
        Parcel p = request(FILE_COPY), r = Parcel.obtain();
        try {
            p.writeInt(sourceRoot); p.writeString(source); p.writeInt(destinationRoot); p.writeString(destination);
            transact(FILE_COPY, p, r); return r.readBundle();
        } finally { p.recycle(); r.recycle(); }
    }
    public Bundle replaceAtomic(int root, String destination, byte[] bytes) throws RemoteException {
        if (bytes == null || bytes.length > 65536) throw new IllegalArgumentException("Inline replacement must be 0..65536 bytes");
        Parcel p = request(FILE_REPLACE_ATOMIC), r = Parcel.obtain();
        try {
            p.writeInt(root); p.writeString(destination); p.writeInt(0); p.writeByteArray(bytes);
            transact(FILE_REPLACE_ATOMIC, p, r); return r.readBundle();
        } finally { p.recycle(); r.recycle(); }
    }
    /** The caller keeps its read-only regular-file descriptor; the backend owns its transferred duplicate. */
    public Bundle replaceAtomic(int root, String destination, ParcelFileDescriptor source) throws RemoteException {
        if (source == null) throw new IllegalArgumentException("Replacement source required");
        Parcel p = request(FILE_REPLACE_ATOMIC), r = Parcel.obtain();
        try {
            p.writeInt(root); p.writeString(destination); p.writeInt(1); p.writeTypedObject(source, 0);
            transact(FILE_REPLACE_ATOMIC, p, r); return r.readBundle();
        } finally { p.recycle(); r.recycle(); }
    }
}
