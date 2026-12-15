package com.demo.daniel.model.dto;

import lombok.Data;

@Data
public class UserSignatureDTO {

    /**
     * 手写签名图片,前端 canvas 导出的 dataURL;传空表示清除签名
     */
    private String signature;
}
