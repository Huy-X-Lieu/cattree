package io.github.huyxlieu.cattree.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.UUID;


@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ProblemDetail handleApiException(ApiException ex){
        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(ex.getStatus(), ex.getMessage());
        problem.setProperty("code", ex.getCode());
        return problem;
    }

    /** Everything nobody expected. The caller get an id, and the details go to the lod only.*/
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex){
        String errorId = UUID.randomUUID().toString();
        log.error("Unexpected error {}", errorId, ex);
        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                        "Something went wrong on our side.");
        problem.setProperty("code", "INTERNAL_ERROR");
        problem.setProperty("errorId", errorId);
        return problem;
    }
}
