package com.init.kwave.common;

import com.init.kwave.common.exception.GlobalExceptionHandler;
import com.init.kwave.common.response.ErrorResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTypeMismatchTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void 숫자_파라미터에_문자가_오면_400과_파라미터_이름을_돌려준다() {
        MethodArgumentTypeMismatchException e =
                new MethodArgumentTypeMismatchException("abc", Integer.class, "yearFrom", null, null);

        ResponseEntity<ErrorResponse> response = handler.handleTypeMismatch(e);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("INVALID_REQUEST");
        assertThat(response.getBody().message()).contains("yearFrom");
    }
}
