package rikka.shizuku;

/** Additive V1 extension on the existing EmbeddedIntegration channel. */
public final class GameApiProtocol {
    private GameApiProtocol() {}
    public static final int VERSION = 1, CONTROL_OPERATION = 15;
    public static final int TRANSACTION = 0x00e05301;
    public static final String DESCRIPTOR = "moe.shizuku.server.EmbeddedIntegration";
    public static final String FIRST_TARGET = "com.dts.freefiremax";
    public static final int PACKAGE_STATE = 1, GOS_INFO = 2, GFI_STATE = 3,
            SET_GFI = 4, REAPPLY_POLICY = 5;
    public static final int OBSERVED = 0, REQUEST_DISPATCHED = 1, UNCERTAIN = 2, ERROR = 3;
    public static final int NO_ERROR = 0, UNAUTHORIZED = 1, BACKEND_UNAVAILABLE = 2,
            UNSUPPORTED_BACKEND = 3, UNSUPPORTED_GOS = 4, SERVICE_UNAVAILABLE = 5,
            BUSY = 6, INVALID_REQUEST = 7, MALFORMED_RESPONSE = 8,
            VENDOR_REJECTED = 9, TIMEOUT = 10, TRANSPORT_FAILURE = 11, INTERNAL_ERROR = 12;
    public static final int NOT_SENT = 0, SENT = 1, MAY_HAVE_BEEN_SENT = 2;
    public static final int UNKNOWN = 0, FALSE = 1, TRUE = 2;
}
