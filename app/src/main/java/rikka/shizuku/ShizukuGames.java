package rikka.shizuku;

import android.os.Bundle;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import static rikka.shizuku.GameApiProtocol.*;

/** Typed Samsung game operations. Use off the UI thread after ordinary Shizuku authorization. */
public final class ShizukuGames {
    private ShizukuGames() {}
    public enum State { UNKNOWN, FALSE, TRUE }
    public enum Status { OBSERVED, REQUEST_DISPATCHED, UNCERTAIN, ERROR }
    public enum Dispatch { NOT_SENT, SENT, MAY_HAVE_BEEN_SENT }
    public enum Error {
        NONE, UNAUTHORIZED, BACKEND_UNAVAILABLE, UNSUPPORTED_BACKEND, UNSUPPORTED_GOS,
        SERVICE_UNAVAILABLE, BUSY, INVALID_REQUEST, MALFORMED_RESPONSE,
        VENDOR_REJECTED, TIMEOUT, TRANSPORT_FAILURE, INTERNAL_ERROR
    }
    public static final class GosInfo {
        public final String versionName;
        public final long versionCode;
        public final boolean supportedContract;
        GosInfo(Bundle b) {
            versionName = string(b, "versionName"); versionCode = number(b, "versionCode").longValue();
            supportedContract = bool(b, "supportedContract");
        }
    }
    public static final class GfiState {
        public final State available, usingPackageValue, enabledByUser, enabledByServer,
                effectiveEnabled, forced, inherited;
        /** Logical GOS flags do not establish that SurfaceFlinger is interpolating. */
        public final State frameBoosterActive = State.UNKNOWN;
        GfiState(Bundle b) {
            available = state(b, "available"); usingPackageValue = state(b, "usingPackageValue");
            enabledByUser = state(b, "enabledByUser"); enabledByServer = state(b, "enabledByServer");
            effectiveEnabled = state(b, "effectiveEnabled"); forced = state(b, "forced");
            inherited = state(b, "inherited");
        }
    }
    public static final class PackageState {
        public final boolean installed;
        public final State running, foregroundProcess;
        public final Integer performanceMode, customSiopMode;
        public final Double defaultDfsValue, customDfsValue;
        PackageState(Bundle b) {
            installed = bool(b, "installed"); running = state(b, "running");
            foregroundProcess = state(b, "foregroundProcess");
            performanceMode = optionalInt(b, "performanceMode"); customSiopMode = optionalInt(b, "customSiopMode");
            defaultDfsValue = optionalDouble(b, "defaultDfsValue"); customDfsValue = optionalDouble(b, "customDfsValue");
        }
    }
    public static final class Result {
        public final int protocolVersion;
        public final String packageName, stage;
        public final long observedAtElapsedMs;
        public final Status status;
        public final Error error;
        public final Dispatch mutationDispatch;
        public final GosInfo gos;
        public final PackageState packageState;
        public final GfiState gfi;
        private Result(Bundle b) {
            protocolVersion = integer(b, "protocol");
            if (protocolVersion != VERSION) throw new IllegalArgumentException("Unsupported game protocol");
            packageName = string(b, "package"); stage = string(b, "stage");
            status = enumValue(Status.values(), integer(b, "status"));
            error = enumValue(Error.values(), integer(b, "error"));
            mutationDispatch = enumValue(Dispatch.values(), integer(b, "mutationDispatch"));
            observedAtElapsedMs = number(b, "observedAtElapsedMs").longValue();
            gos = b.getBundle("gos") == null ? null : new GosInfo(b.getBundle("gos"));
            packageState = b.getBundle("packageState") == null ? null : new PackageState(b.getBundle("packageState"));
            gfi = b.getBundle("gfi") == null ? null : new GfiState(b.getBundle("gfi"));
        }
        public boolean hasObservation() { return status == Status.OBSERVED; }
        /** A dispatch or observation alone is never proof of physical interpolation. */
        public boolean needsReconciliation() { return status == Status.UNCERTAIN; }
    }
    public static ShizukuGames connect() { return new ShizukuGames(); }
    public Result getPackageState(String packageName) { return call(PACKAGE_STATE, packageName, false); }
    public Result getGosInfo() { return call(GOS_INFO, FIRST_TARGET, false); }
    public Result getGfiState(String packageName) { return call(GFI_STATE, packageName, false); }
    /** Changes the package's logical user selection; reapplyPolicy is deliberately explicit. */
    public Result setGfiEnabled(String packageName, boolean enabled) { return call(SET_GFI, packageName, enabled); }
    public Result reapplyPolicy(String packageName) { return call(REAPPLY_POLICY, packageName, false); }
    private static Result local(String name, int error, int dispatch, String stage) {
        Bundle b = new Bundle(); b.putInt("protocol", VERSION); b.putString("package", name == null ? "" : name);
        b.putString("stage", stage); b.putInt("status", dispatch == NOT_SENT ? ERROR : UNCERTAIN);
        b.putInt("error", error); b.putInt("mutationDispatch", dispatch); b.putLong("observedAtElapsedMs", 0);
        return new Result(b);
    }
    private Result call(int operation, String name, boolean enabled) {
        if (!FIRST_TARGET.equals(name)) return local(name, INVALID_REQUEST, NOT_SENT, "target");
        if (Looper.myLooper() == Looper.getMainLooper())
            throw new IllegalStateException("Game API calls require a background thread");
        IBinder backend = Shizuku.getBinder();
        if (backend == null) return local(name, BACKEND_UNAVAILABLE, NOT_SENT, "connect");
        Parcel p = Parcel.obtain(), r = Parcel.obtain(); boolean submitted = false;
        boolean mutation = operation == SET_GFI || operation == REAPPLY_POLICY;
        try {
            p.writeInterfaceToken(DESCRIPTOR); p.writeInt(CONTROL_OPERATION); p.writeInt(VERSION);
            p.writeInt(operation); p.writeString(name); if (operation == SET_GFI) p.writeInt(enabled ? 1 : 0);
            submitted = true;
            if (!backend.transact(TRANSACTION, p, r, 0))
                return local(name, UNSUPPORTED_BACKEND, NOT_SENT, "extension");
            r.readException();
            if (r.dataSize() > 16384 || r.hasFileDescriptors())
                return local(name, MALFORMED_RESPONSE, mutation ? MAY_HAVE_BEEN_SENT : NOT_SENT, "reply");
            Bundle b = r.readBundle(ShizukuGames.class.getClassLoader());
            if (r.dataAvail() != 0) throw new IllegalArgumentException("Trailing game result data");
            Result result = new Result(b);
            if (!name.equals(result.packageName)) throw new IllegalArgumentException("Unexpected result target");
            validate(result, operation, mutation);
            return result;
        } catch (SecurityException denied) {
            return local(name, UNAUTHORIZED, mutation && submitted ? MAY_HAVE_BEEN_SENT : NOT_SENT, "authorization");
        } catch (UnsupportedOperationException unavailable) {
            return local(name, UNSUPPORTED_BACKEND, NOT_SENT, "extension");
        } catch (RemoteException failure) {
            return local(name, TRANSPORT_FAILURE, mutation && submitted ? MAY_HAVE_BEEN_SENT : NOT_SENT, "transport");
        } catch (RuntimeException malformed) {
            return local(name, MALFORMED_RESPONSE, mutation && submitted ? MAY_HAVE_BEEN_SENT : NOT_SENT, "reply");
        } finally { p.recycle(); r.recycle(); }
    }
    private static void validate(Result result, int operation, boolean mutation) {
        if (result.observedAtElapsedMs < 0 || (!mutation && result.mutationDispatch != Dispatch.NOT_SENT))
            throw new IllegalArgumentException("Inconsistent result metadata");
        if (result.status == Status.OBSERVED) {
            if (result.error != Error.NONE || result.gos == null || operation == REAPPLY_POLICY
                    || (operation != GOS_INFO && result.gfi == null)
                    || (operation == PACKAGE_STATE && result.packageState == null)
                    || (mutation && result.mutationDispatch != Dispatch.SENT))
                throw new IllegalArgumentException("Incomplete observation");
        } else if (result.status == Status.REQUEST_DISPATCHED) {
            if (operation != REAPPLY_POLICY || result.error != Error.NONE || result.mutationDispatch != Dispatch.SENT)
                throw new IllegalArgumentException("Inconsistent dispatch");
        } else if (result.error == Error.NONE || (result.status == Status.ERROR && result.mutationDispatch != Dispatch.NOT_SENT)) {
            throw new IllegalArgumentException("Inconsistent failure");
        }
    }
    private static Object required(Bundle b, String key) {
        if (b == null || !b.containsKey(key)) throw new IllegalArgumentException("Missing result field");
        return b.get(key);
    }
    private static String string(Bundle b, String key) {
        Object v = required(b, key);
        if (!(v instanceof String) || ((String) v).length() > 255) throw new IllegalArgumentException("Invalid result string");
        return (String) v;
    }
    private static Number number(Bundle b, String key) {
        Object v = required(b, key); if (!(v instanceof Integer) && !(v instanceof Long)) throw new IllegalArgumentException("Invalid result number");
        return (Number) v;
    }
    private static int integer(Bundle b, String key) {
        Object v = required(b, key); if (!(v instanceof Integer)) throw new IllegalArgumentException("Invalid result integer");
        return (Integer) v;
    }
    private static boolean bool(Bundle b, String key) {
        Object v = required(b, key); if (!(v instanceof Boolean)) throw new IllegalArgumentException("Invalid result boolean");
        return (Boolean) v;
    }
    private static State state(Bundle b, String key) { return enumValue(State.values(), integer(b, key)); }
    private static <T> T enumValue(T[] values, int code) {
        if (code < 0 || code >= values.length) throw new IllegalArgumentException("Invalid result enum");
        return values[code];
    }
    private static Integer optionalInt(Bundle b, String key) { return b.containsKey(key) ? integer(b, key) : null; }
    private static Double optionalDouble(Bundle b, String key) {
        if (!b.containsKey(key)) return null;
        Object v = b.get(key);
        if (!(v instanceof Double) || !Double.isFinite((Double) v)) throw new IllegalArgumentException("Invalid result decimal");
        return (Double) v;
    }
}
