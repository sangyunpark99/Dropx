package com.sangyunpark99.dropx.exception;

import com.sangyunpark99.dropx.user.exception.UserErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void BusinessException은_ErrorCode의_상태코드와_코드_메시지로_응답한다() {
        ResponseEntity<ErrorResponse> response =
                handler.handleBusinessException(new BusinessException(UserErrorCode.USER_NOT_FOUND));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isEqualTo(new ErrorResponse("U001", "존재하지 않는 사용자입니다."));
    }

    @Test
    void IllegalArgumentException은_400과_예외_메시지로_응답한다() {
        ResponseEntity<ErrorResponse> response =
                handler.handleIllegalArgumentException(new IllegalArgumentException("올바른 재고를 입력해주세요."));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isEqualTo(new ErrorResponse("G001", "올바른 재고를 입력해주세요."));
    }

    @Test
    void 예상하지_못한_예외는_500과_고정_메시지로_응답한다() {
        ResponseEntity<ErrorResponse> response = handler.handleException(new RuntimeException("내부 정보"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isEqualTo(new ErrorResponse("G002", "서버 내부 오류가 발생했습니다."));
    }
}
