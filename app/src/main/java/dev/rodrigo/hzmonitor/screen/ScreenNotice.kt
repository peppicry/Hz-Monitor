package dev.rodrigo.hzmonitor.screen

import android.content.Context
import androidx.annotation.StringRes
import dev.rodrigo.hzmonitor.R

/** The remote service has no Activity resources. Only the UI resolves these names. */
internal enum class ScreenNotice(@param:StringRes val text: Int) {
    CHOOSE_TARGET(R.string.choose_target),
    INVALID_OPERATION(R.string.invalid_operation),
    DIMENSION_LIMITS(R.string.dimension_limits),
    DENSITY_LIMITS(R.string.density_limits),
    NAME_LIMIT(R.string.name_limit),
    LEGEND_LIMIT(R.string.legend_limit),
    INVALID_RESOLUTION(R.string.invalid_resolution),
    INVALID_WIDTH(R.string.invalid_width),
    INVALID_HEIGHT(R.string.invalid_height),
    INVALID_DENSITY(R.string.invalid_density),
    UNAUTHORIZED(R.string.unauthorized),
    INVALID_REQUEST(R.string.invalid_request),
    NO_CONNECTION(R.string.no_connection),
    LOST_SHIZUKU(R.string.lost_shizuku),
    NO_PREVIOUS(R.string.no_previous),
    FINISH_TEST(R.string.finish_test),
    VERIFY_FAILED(R.string.verify_failed),
    ALREADY_RESTORED(R.string.already_restored),
    NO_TEST(R.string.no_test),
    RECOVER_FIRST(R.string.recover_first),
    ALREADY_APPLIED(R.string.already_applied),
    CONNECT_SHIZUKU(R.string.connect_shizuku),
    PERMISSION_TIMEOUT(R.string.permission_timeout),
    AUTHORIZE_SHIZUKU(R.string.authorize_shizuku),
    SHIZUKU_TIMEOUT(R.string.shizuku_timeout),
    OPERATION_FAILED(R.string.operation_failed),
    PRESET_LIMIT(R.string.preset_limit),
    PRESET_WRITE_FAILED(R.string.preset_write_failed),
    FILE_TOO_LARGE(R.string.file_too_large),
    FILE_UNKNOWN(R.string.file_unknown),
    PRESET_READ_FAILED(R.string.preset_read_failed),
    TEST_TIMEOUT(R.string.test_timeout),
    NOT_PREPARED(R.string.not_prepared),
    DISPLAY_CHANGED(R.string.display_changed),
    UNCONFIRMED(R.string.unconfirmed),
    CONFIRMATION_TIMEOUT(R.string.confirmation_timeout),
    APPLY_FAILED(R.string.apply_failed),
    NO_CONFIRMATION(R.string.no_confirmation),
    CHANGED_TEST(R.string.changed_test),
    KEPT(R.string.kept),
    CONFIRMATION_FAILED(R.string.confirmation_failed),
    TEST_FINISHED(R.string.test_finished),
    INVALID_TEST(R.string.invalid_test),
    RESTORE_UNCONFIRMED(R.string.restore_unconfirmed),
    RETRY_RESTORE(R.string.retry_restore),
    NO_DISPLAY_DETAILS(R.string.no_display_details),
    SYSTEM_DENIED(R.string.system_denied),
    FOREGROUND_USER(R.string.foreground_user),
    READ_TIMEOUT(R.string.read_timeout),
    READ_DENIED(R.string.read_denied),
    RESTORED(R.string.restored);

    companion object {
        private val byName = entries.associateBy { it.name }

        fun failure(action: ScreenNotice, error: Throwable): String =
            listOfNotNull(action.name, byName[error.message]?.name).joinToString("|")

        fun render(context: Context, message: String): String =
            message.split('|').mapNotNull { byName[it] }.distinct()
                .joinToString(" ") { context.getString(it.text) }
                .ifEmpty { context.getString(R.string.operation_failed) }
    }
}
