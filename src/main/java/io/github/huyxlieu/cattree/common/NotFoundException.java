package io.github.huyxlieu.cattree.common;

import org.springframework.http.HttpStatus;

public class NotFoundException extends ApiException {

    public NotFoundException(String code, String message){
        super(HttpStatus.NOT_FOUND, code, message);
    }
}
