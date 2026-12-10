package com.epi.nfctester.emv

/** Tag numbers used in code. Names and descriptions live in the tag dictionary. */
object Tags {
    const val FCI_TEMPLATE = 0x6FL
    const val DF_NAME = 0x84L
    const val FCI_PROPRIETARY = 0xA5L
    const val FCI_ISSUER_DISCRETIONARY = 0xBF0CL
    const val DIRECTORY_ENTRY = 0x61L
    const val AID = 0x4FL
    const val APPLICATION_LABEL = 0x50L
    const val PRIORITY_INDICATOR = 0x87L
    const val KERNEL_IDENTIFIER = 0x9F2AL
    const val ASRPD = 0x9F0AL
    const val PDOL = 0x9F38L
    const val LANGUAGE_PREFERENCE = 0x5F2DL
    const val PREFERRED_NAME = 0x9F12L
    const val RESPONSE_FORMAT_1 = 0x80L
    const val RESPONSE_FORMAT_2 = 0x77L
    const val AIP = 0x82L
    const val AFL = 0x94L
    const val RECORD_TEMPLATE = 0x70L
    const val CDOL1 = 0x8CL
    const val CDOL2 = 0x8DL
    const val CVM_LIST = 0x8EL
    const val CID = 0x9F27L
    const val ATC = 0x9F36L
    const val APPLICATION_CRYPTOGRAM = 0x9F26L
    const val IAD = 0x9F10L
    const val WALLET_STATUS = 0xDF4BL
    const val AMOUNT_AUTHORISED = 0x9F02L
    const val AMOUNT_OTHER = 0x9F03L
    const val TERMINAL_COUNTRY = 0x9F1AL
    const val TRANSACTION_CURRENCY = 0x5F2AL
    const val TRANSACTION_DATE = 0x9AL
    const val TRANSACTION_TIME = 0x9F21L
    const val TRANSACTION_TYPE = 0x9CL
    const val TERMINAL_TYPE = 0x9F35L
    const val TTQ = 0x9F66L
    const val UNPREDICTABLE_NUMBER = 0x9F37L
    const val MERCHANT_NAME_LOCATION = 0x9F4EL
}
