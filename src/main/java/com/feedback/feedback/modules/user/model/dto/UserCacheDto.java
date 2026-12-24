package com.feedback.feedback.modules.user.model.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor // Vital para que Jackson pueda deserializar el JSON
public class UserCacheDto {
    private String username;
    private String password;
    private Boolean active;
    private List<String> authorities;
}
