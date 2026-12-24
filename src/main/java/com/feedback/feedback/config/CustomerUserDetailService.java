package com.feedback.feedback.config;

import com.feedback.feedback.common.util.UserCacheService;
import com.feedback.feedback.modules.user.model.dto.UserCacheDto;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@RequiredArgsConstructor
@Service
public class CustomerUserDetailService implements UserDetailsService {

    private final UserCacheService userCacheService;

    @Override
    public UserDetails loadUserByUsername(@NonNull String username) throws UsernameNotFoundException {
        // Al llamar a otro bean, cruzamos la frontera del Proxy de Spring AOP y el caché se activa
        UserCacheDto cachedData = userCacheService.getUserDataForCache(username);

        List<GrantedAuthority> authorities = new ArrayList<>();
        if (cachedData.getAuthorities() != null) {
            for (String auth : cachedData.getAuthorities()) {
                authorities.add(new SimpleGrantedAuthority(auth));
            }
        }

        boolean enabled = Boolean.TRUE.equals(cachedData.getActive());
        return User.withUsername(cachedData.getUsername())
                .password(cachedData.getPassword())
                .authorities(authorities)
                .disabled(!enabled)
                .build();
    }
}
