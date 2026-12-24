package com.feedback.feedback.modules.role.service.impl;

import com.feedback.feedback.common.cache.CacheEvictionService;
import com.feedback.feedback.common.cache.CacheNames;
import com.feedback.feedback.common.exception.EntityNotFoundException;
import com.feedback.feedback.common.mapper.RoleMapper;
import com.feedback.feedback.modules.privilege.entity.PrivilegeEntity;
import com.feedback.feedback.modules.privilege.entity.RolePrivilegeEntity;
import com.feedback.feedback.modules.privilege.repository.PrivilegeRepository;
import com.feedback.feedback.modules.privilege.repository.RolePrivilegeRepository;
import com.feedback.feedback.modules.role.model.dto.RoleRequestDto;
import com.feedback.feedback.modules.role.model.dto.RoleResponseDto;
import com.feedback.feedback.modules.role.model.entity.RoleEntity;
import com.feedback.feedback.modules.role.repository.RoleRepository;
import com.feedback.feedback.modules.role.service.RoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class RoleServiceImpl implements RoleService {

    private final PrivilegeRepository privilegeRepository;
    private final RolePrivilegeRepository rolePrivilegeRepository;
    private final RoleRepository roleRepository;
    private final CacheEvictionService cacheEvictionService;

    @Override
    public RoleResponseDto createRole(RoleRequestDto roleRequestDto) {
        if (!roleRepository.existsByName(roleRequestDto.getName())) {
            RoleEntity roleEntity = RoleMapper.toEntity(roleRequestDto);
            roleEntity.setActive(true);
            roleEntity = roleRepository.save(roleEntity);
            cacheEvictionService.evictRoleCaches(roleEntity.getId());
            return RoleMapper.toDto(roleEntity);
        }
        throw new RuntimeException("El rol ya existe");
    }

    @Override
    @Cacheable(value = CacheNames.ROLE_BY_ID, key = "#id", sync = true)
    public RoleResponseDto getRoleById(Long id) {
        RoleEntity roleEntity = roleRepository.findById(id).orElseThrow(
                () -> new EntityNotFoundException("El rol con id " + id + " no existe")
        );
        return RoleMapper.toDto(roleEntity);
    }

    @Override
    public RoleResponseDto updateRole(Long id, RoleRequestDto roleRequestDto) {
        if (roleRepository.existsByName(roleRequestDto.getName())) {
            RoleEntity roleEntity = roleRepository.findById(id).orElseThrow(
                    () -> new EntityNotFoundException("El rol con id " + id + " no existe")
            );
            roleEntity.setName(roleRequestDto.getName());
            roleEntity.setDescription(roleRequestDto.getDescription());
            roleRepository.save(roleEntity);
            cacheEvictionService.evictRoleCaches(id);
            return RoleMapper.toDto(roleEntity);
        }
        throw new RuntimeException("El rol con id " + id + " no existe");
    }

    @Override
    @Cacheable(value = CacheNames.ROLES_ALL, key = "'" + CacheNames.ALL_KEY + "'", sync = true)
    public List<RoleResponseDto> getAllRoles() {
        return RoleMapper.toListDto(roleRepository.findAll());
    }

    @Override
    public void deleteRole(Long id) {
        RoleEntity role = roleRepository.findById(id).orElseThrow(
                () -> new EntityNotFoundException("El rol con id " + id + " no existe")
        );
        role.setActive(false);
        roleRepository.save(role);
        cacheEvictionService.evictRoleCaches(id);
    }

    @Override
    public String assignPrivilegeToRole(Long roleId, Long privilegeId) {
        RoleEntity roleTemp;
        PrivilegeEntity privilege;
        if (rolePrivilegeRepository.findByRoleIdAndPrivilegesId(roleId, privilegeId).isPresent()) {
            RolePrivilegeEntity rp = rolePrivilegeRepository.findByRoleIdAndPrivilegesId(roleId, privilegeId).get();
            rp.setActive(true);
            rolePrivilegeRepository.save(rp);
            roleTemp = rp.getRole();
            privilege = rp.getPrivilege();
        } else {
            roleTemp = roleRepository.findById(roleId).orElseThrow(
                    () -> new EntityNotFoundException("El rol con id " + roleId + " no existe")
            );
            privilege = privilegeRepository.findById(privilegeId).orElseThrow(
                    () -> new EntityNotFoundException("El privilegio con id " + privilegeId + " no existe")
            );
            RolePrivilegeEntity rp = new RolePrivilegeEntity();
            rp.setRole(roleTemp);
            rp.setPrivilege(privilege);
            rp.setActive(true);
            rolePrivilegeRepository.save(rp);
        }
        cacheEvictionService.evictRoleCaches(roleId);
        return "Privilegio  " + privilege.getName() + " asignado al rol " + roleTemp.getName();
    }

    @Override
    public String removePrivilegeFromRole(Long roleId, Long privilegeId) {
        RoleEntity role = roleRepository.findById(roleId).orElseThrow();
        PrivilegeEntity privilege = privilegeRepository.findById(privilegeId).orElseThrow();
        RolePrivilegeEntity rp = rolePrivilegeRepository.findByRoleAndPrivilegeAndActive(role, privilege, true).orElseThrow();
        rp.setActive(false);
        rolePrivilegeRepository.save(rp);
        cacheEvictionService.evictRoleCaches(roleId);
        return "Privilegio  " + privilege.getName() + " removido del rol " + role.getName();
    }
}
