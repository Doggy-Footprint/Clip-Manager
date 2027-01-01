package com.doggy.clip_manager.feature.network

import androidx.annotation.StringRes

@get:StringRes
internal val RemoteFailure.message: Int
    get() = when (this) {
        RemoteFailure.UNKNOWN_HOST -> R.string.feature_network_failure_unknown_host
        RemoteFailure.UNREACHABLE -> R.string.feature_network_failure_unreachable
        RemoteFailure.NO_ANSWER -> R.string.feature_network_failure_no_answer
        RemoteFailure.NOT_SMB -> R.string.feature_network_failure_not_smb
        RemoteFailure.LOGIN_REFUSED -> R.string.feature_network_failure_login_refused
        RemoteFailure.GUEST_INSTEAD -> R.string.feature_network_failure_guest_instead
        RemoteFailure.GUEST_REFUSED -> R.string.feature_network_failure_guest_refused
        RemoteFailure.NO_CREDENTIALS -> R.string.feature_network_failure_no_credentials
        RemoteFailure.NO_SUCH_SHARE -> R.string.feature_network_failure_no_such_share
        RemoteFailure.ACCESS_DENIED -> R.string.feature_network_failure_access_denied
        RemoteFailure.NOT_FOUND -> R.string.feature_network_failure_not_found
        RemoteFailure.IN_USE -> R.string.feature_network_failure_in_use
        RemoteFailure.CONNECTION_LOST -> R.string.feature_network_failure_connection_lost
        RemoteFailure.NOT_TAPPED -> R.string.feature_network_failure_not_tapped
        RemoteFailure.REFUSED -> R.string.feature_network_failure_refused
    }
