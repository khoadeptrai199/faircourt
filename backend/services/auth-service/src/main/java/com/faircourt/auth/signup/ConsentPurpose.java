package com.faircourt.auth.signup;

/** What a new account agrees to, one checkbox each (Public signup design 5.5, OD-45 = b). Values equal the DB CHECK. */
public enum ConsentPurpose {
    /** The email address is used for sign-in, codes and security mails. */
    ACCOUNT,
    /** The name and the host-recorded level are shown to the hosts of joined games. */
    PLAY
}
