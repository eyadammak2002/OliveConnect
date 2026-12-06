package oliveconnectBE.events;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** BigDecimal.equals compare aussi l'échelle : 1.0 et 1.00 sont pourtant la même surface (SonarQube S9351). */
class BusinessEventTrackerDecimalTests {

    @Test
    void sameValueWithDifferentScaleIsTheSameArea() {
        assertTrue(BusinessEventTracker.sameDecimal(new BigDecimal("1.0"), new BigDecimal("1.00")));
        assertTrue(BusinessEventTracker.sameDecimal(new BigDecimal("12.50"), new BigDecimal("12.5")));
    }

    @Test
    void differentValuesAreDifferent() {
        assertFalse(BusinessEventTracker.sameDecimal(new BigDecimal("1.0"), new BigDecimal("1.01")));
    }

    @Test
    void nullsAreHandled() {
        assertTrue(BusinessEventTracker.sameDecimal(null, null));
        assertFalse(BusinessEventTracker.sameDecimal(null, BigDecimal.ONE));
        assertFalse(BusinessEventTracker.sameDecimal(BigDecimal.ONE, null));
    }
}
