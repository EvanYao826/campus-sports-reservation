package com.campus.sports.vo;

import java.util.List;

public record AccessOptionsVO(List<RoleVO> roles, List<PermissionVO> permissions, List<VenueOptionVO> venues) {}
