package com.luislipinski.trucklife.career.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class CourierPolicyTest {
    @Test
    void averagesRatingsAndRequiresEnoughGoodDeliveries() {
        assertThat(CourierPolicy.averageRating(List.of())).isEqualByComparingTo("0");
        assertThat(CourierPolicy.averageRating(ratings(5, 4, 4))).isEqualByComparingTo("4.33");
        assertThat(CourierPolicy.earnsBonus(ratings(5, 5))).isFalse();
        assertThat(CourierPolicy.earnsBonus(ratings(5, 5, 4))).isTrue();
        assertThat(CourierPolicy.earnsBonus(ratings(5, 4, 4))).isFalse();
        assertThat(CourierPolicy.earnsSponsorship(9, new BigDecimal("5.00"))).isFalse();
        assertThat(CourierPolicy.earnsSponsorship(10, new BigDecimal("3.99"))).isFalse();
        assertThat(CourierPolicy.earnsSponsorship(10, new BigDecimal("4.00"))).isTrue();
        assertThat(CourierPolicy.averageRating(Collections.nCopies(10, (short) 4))).isEqualByComparingTo("4.00");
    }

    @Test
    void convertsTheSchoolPriceToTheCareerCurrency() {
        assertThat(CourierPolicy.cdlSchoolPrice(BigDecimal.ONE)).isEqualByComparingTo("5000.00");
        assertThat(CourierPolicy.cdlSchoolPrice(new BigDecimal("0.85609109"))).isEqualByComparingTo("4280.46");
        assertThat(CourierPolicy.isCourier((short) 0)).isTrue();
        assertThat(CourierPolicy.isCourier((short) 1)).isFalse();
    }

    private List<Short> ratings(int... values) {
        return java.util.Arrays.stream(values).mapToObj(value -> (short) value).toList();
    }
}
