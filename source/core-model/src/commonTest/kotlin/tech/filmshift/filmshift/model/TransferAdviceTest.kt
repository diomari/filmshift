package tech.filmshift.filmshift.model

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TransferAdviceTest {

    @Test fun logConversionOnRec709Footage_warns() {
        val msg = TransferAdvice.check(InputTransfer.REC709, lutIsLogConversion = true)
        assertNotNull(msg)
        assertTrue(msg.contains("already"))
    }

    @Test fun creativeLutOnLogFootage_warns() {
        val msg = TransferAdvice.check(InputTransfer.SLOG3, lutIsLogConversion = false)
        assertNotNull(msg)
        assertTrue(msg.lowercase().contains("log"))
    }

    @Test fun logConversionOnLogFootage_isFine() {
        assertNull(TransferAdvice.check(InputTransfer.SLOG3, lutIsLogConversion = true))
    }

    @Test fun creativeLutOnRec709_isFine() {
        assertNull(TransferAdvice.check(InputTransfer.REC709, lutIsLogConversion = false))
    }

    @Test fun unknownTransfer_neverWarns() {
        assertNull(TransferAdvice.check(InputTransfer.UNKNOWN, lutIsLogConversion = true))
        assertNull(TransferAdvice.check(InputTransfer.UNKNOWN, lutIsLogConversion = false))
    }

    /**
     * HLG counts as log for grading purposes (InputTransfer.isLog), and it is
     * the transfer VideoProbe actually tags HDR phone footage with — so this is
     * the path most real users will hit, not SLOG3.
     */
    @Test fun creativeLutOnHlgFootage_warns() {
        assertNotNull(TransferAdvice.check(InputTransfer.HLG, lutIsLogConversion = false))
    }
}
