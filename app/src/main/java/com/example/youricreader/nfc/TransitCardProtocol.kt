package com.example.youricreader.nfc

/**
 * Read-only FeliCa commands for compatible Japanese transit cards.
 *
 * FeliCa defines the framing and command codes; the transit-card format defines the system,
 * attribute service and balance offsets. These values do not authenticate the card's issuer.
 */
internal object TransitCardProtocol {
    // Transit-card layout, also illustrated in the vendor SDK example:
    // https://www.biz-collections.com/support/webpages/html/onlinemanual/browser_sd/crs/pac/rtm/rtm4m2.htm
    private const val TRANSIT_SYSTEM_CODE = 0x0003
    private const val CARD_ATTRIBUTE_SERVICE_CODE = 0x008B
    private const val CARD_ATTRIBUTE_BLOCK_NUMBER = 0
    private const val BALANCE_LOW_BYTE_OFFSET = 11
    private const val BALANCE_HIGH_BYTE_OFFSET = 12

    // FeliCa command framing: https://www.sony.co.jp/en/Products/felica/business/tech-support/
    private const val POLLING_COMMAND_CODE = 0x00
    private const val POLLING_RESPONSE_CODE = 0x01
    private const val READ_WITHOUT_ENCRYPTION_COMMAND_CODE = 0x06
    private const val READ_WITHOUT_ENCRYPTION_RESPONSE_CODE = 0x07
    private const val POLLING_REQUEST_SIZE = 6
    private const val POLLING_RESPONSE_SIZE = 18
    private const val READ_SINGLE_BLOCK_REQUEST_SIZE = 16
    private const val POLLING_NO_EXTRA_RESPONSE_DATA = 0x00
    private const val POLLING_SINGLE_TIME_SLOT = 0x00
    private const val SERVICE_COUNT = 1
    private const val BLOCK_COUNT = 1
    // Two-byte block-list element, access mode zero, service index zero.
    private const val SHORT_BLOCK_LIST_ELEMENT = 0x80
    private const val SUCCESS_STATUS = 0x00
    private const val IDM_OFFSET = 2
    private const val IDM_SIZE = 8
    private const val STATUS_FLAG_1_OFFSET = IDM_OFFSET + IDM_SIZE
    private const val STATUS_FLAG_2_OFFSET = STATUS_FLAG_1_OFFSET + 1
    private const val BLOCK_COUNT_OFFSET = STATUS_FLAG_2_OFFSET + 1
    private const val BLOCK_DATA_OFFSET = BLOCK_COUNT_OFFSET + 1
    private const val FELICA_BLOCK_SIZE = 16
    private const val READ_SINGLE_BLOCK_RESPONSE_SIZE = BLOCK_DATA_OFFSET + FELICA_BLOCK_SIZE

    fun pollingCommand(): ByteArray = byteArrayOf(
        POLLING_REQUEST_SIZE.toByte(),
        POLLING_COMMAND_CODE.toByte(),
        TRANSIT_SYSTEM_CODE.highByte(),
        TRANSIT_SYSTEM_CODE.lowByte(),
        POLLING_NO_EXTRA_RESPONSE_DATA.toByte(),
        POLLING_SINGLE_TIME_SLOT.toByte(),
    )

    fun parsePollingResponse(response: ByteArray): ByteArray {
        requireResponse(response.size == POLLING_RESPONSE_SIZE && response[0].unsigned() == response.size)
        requireResponse(response[1].unsigned() == POLLING_RESPONSE_CODE)
        return response.copyOfRange(IDM_OFFSET, IDM_OFFSET + IDM_SIZE)
    }

    fun balanceCommand(idm: ByteArray): ByteArray {
        require(idm.size == IDM_SIZE)
        // Polling uses big-endian system codes; service codes use little-endian order.
        return byteArrayOf(
            READ_SINGLE_BLOCK_REQUEST_SIZE.toByte(),
            READ_WITHOUT_ENCRYPTION_COMMAND_CODE.toByte(),
        ) + idm + byteArrayOf(
            SERVICE_COUNT.toByte(),
            CARD_ATTRIBUTE_SERVICE_CODE.lowByte(),
            CARD_ATTRIBUTE_SERVICE_CODE.highByte(),
            BLOCK_COUNT.toByte(),
            SHORT_BLOCK_LIST_ELEMENT.toByte(),
            CARD_ATTRIBUTE_BLOCK_NUMBER.toByte(),
        )
    }

    fun parseBalanceResponse(response: ByteArray, idm: ByteArray): Int {
        requireResponse(response.size >= BLOCK_COUNT_OFFSET && response[0].unsigned() == response.size)
        requireResponse(response[1].unsigned() == READ_WITHOUT_ENCRYPTION_RESPONSE_CODE)
        requireResponse(response.copyOfRange(IDM_OFFSET, IDM_OFFSET + IDM_SIZE).contentEquals(idm))
        if (response[STATUS_FLAG_1_OFFSET].unsigned() != SUCCESS_STATUS ||
            response[STATUS_FLAG_2_OFFSET].unsigned() != SUCCESS_STATUS
        ) {
            throw CardReadException(CardReadError.UnsupportedCard)
        }
        requireResponse(
            response.size == READ_SINGLE_BLOCK_RESPONSE_SIZE &&
                response[BLOCK_COUNT_OFFSET].unsigned() == BLOCK_COUNT,
        )
        val lowByte = response[BLOCK_DATA_OFFSET + BALANCE_LOW_BYTE_OFFSET].unsigned()
        val highByte = response[BLOCK_DATA_OFFSET + BALANCE_HIGH_BYTE_OFFSET].unsigned()
        return lowByte or (highByte shl 8)
    }

    private fun requireResponse(condition: Boolean) {
        if (!condition) throw CardReadException(CardReadError.InvalidResponse)
    }

    private fun Int.lowByte(): Byte = (this and 0xFF).toByte()
    private fun Int.highByte(): Byte = ((this ushr 8) and 0xFF).toByte()
    private fun Byte.unsigned(): Int = toInt() and 0xFF
}
