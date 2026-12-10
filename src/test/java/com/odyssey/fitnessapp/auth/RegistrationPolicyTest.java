package com.odyssey.fitnessapp.auth;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RegistrationPolicyTest {

    @Test
    void emptyAllowlistClosesRegistration() {
        assertThat(new RegistrationPolicy("").mayRegister("me@x.test")).isFalse();
        assertThat(new RegistrationPolicy(" , ").mayRegister("me@x.test")).isFalse();
    }

    @Test
    void listedEmailsOnlyIgnoringCaseAndSpaces() {
        RegistrationPolicy policy = new RegistrationPolicy(" Me@X.test , other@x.test");

        assertThat(policy.mayRegister("me@x.test")).isTrue();
        assertThat(policy.mayRegister(" OTHER@x.test")).isTrue();
        assertThat(policy.mayRegister("stranger@x.test")).isFalse();
        assertThat(policy.mayRegister("me@x.test.evil")).isFalse();
    }

    @Test
    void starOpensRegistration() {
        assertThat(new RegistrationPolicy("*").mayRegister("anyone@x.test")).isTrue();
    }
}
