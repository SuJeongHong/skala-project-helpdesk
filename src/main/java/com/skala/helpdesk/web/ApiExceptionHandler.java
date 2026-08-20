package com.skala.helpdesk.web;

import com.skala.helpdesk.safety.UnsafeInputException;
import java.net.URI;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException exception) {
        String detail = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return problem(HttpStatus.BAD_REQUEST, "요청 검증 실패", detail, "validation-error");
    }

    @ExceptionHandler(UnsafeInputException.class)
    ProblemDetail unsafe(UnsafeInputException exception) {
        return problem(HttpStatus.BAD_REQUEST, "민감정보 차단", exception.getMessage(), "unsafe-input");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail badRequest(IllegalArgumentException exception) {
        return problem(HttpStatus.BAD_REQUEST, "잘못된 요청", exception.getMessage(), "bad-request");
    }

    @ExceptionHandler(IllegalStateException.class)
    ProblemDetail conflict(IllegalStateException exception) {
        return problem(HttpStatus.CONFLICT, "현재 상태에서 처리할 수 없음", exception.getMessage(), "conflict");
    }

    @ExceptionHandler(SecurityException.class)
    ProblemDetail forbidden(SecurityException exception) {
        return problem(HttpStatus.FORBIDDEN, "권한 없음", exception.getMessage(), "forbidden");
    }

    private ProblemDetail problem(HttpStatus status, String title, String detail, String type) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setType(URI.create("https://helpdesk.local/problems/" + type));
        return problem;
    }
}
