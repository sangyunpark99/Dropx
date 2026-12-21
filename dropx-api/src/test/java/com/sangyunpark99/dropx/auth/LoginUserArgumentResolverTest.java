package com.sangyunpark99.dropx.auth;

import com.sangyunpark99.dropx.exception.BusinessException;
import com.sangyunpark99.dropx.exception.GlobalErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.MethodParameter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginUserArgumentResolverTest {

    private final LoginUserArgumentResolver resolver = new LoginUserArgumentResolver();

    @SuppressWarnings("unused")
    private void handler(@LoginUser Long loginUserId, Long plainId, @LoginUser String wrongType) {
    }

    private MethodParameter parameter(int index) throws NoSuchMethodException {
        Method method = getClass().getDeclaredMethod("handler", Long.class, Long.class, String.class);
        return new MethodParameter(method, index);
    }

    @Test
    void LoginUser가_붙은_Long_파라미터만_지원한다() throws Exception {
        assertThat(resolver.supportsParameter(parameter(0))).isTrue();
        assertThat(resolver.supportsParameter(parameter(1))).isFalse();
        assertThat(resolver.supportsParameter(parameter(2))).isFalse();
    }

    @Test
    void X_User_Id_헤더의_값을_Long으로_반환한다() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-User-Id", "42");

        Object userId = resolver.resolveArgument(parameter(0), null, new ServletWebRequest(request), null);

        assertThat(userId).isEqualTo(42L);
    }

    @Test
    void 헤더가_없으면_UNAUTHORIZED_예외가_발생한다() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MethodParameter parameter = parameter(0);

        assertThatThrownBy(() -> resolver.resolveArgument(parameter, null, new ServletWebRequest(request), null))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(GlobalErrorCode.UNAUTHORIZED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "abc", "1.5", "99999999999999999999"})
    void 헤더가_비었거나_숫자가_아니면_UNAUTHORIZED_예외가_발생한다(String value) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-User-Id", value);
        MethodParameter parameter = parameter(0);

        assertThatThrownBy(() -> resolver.resolveArgument(parameter, null, new ServletWebRequest(request), null))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(GlobalErrorCode.UNAUTHORIZED);
    }
}
