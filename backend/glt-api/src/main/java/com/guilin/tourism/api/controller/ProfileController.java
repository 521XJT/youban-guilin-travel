package com.guilin.tourism.api.controller;

import com.guilin.tourism.common.api.Result;
import com.guilin.tourism.service.profile.VisitorProfileService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 游客画像接口。
 *
 * <pre>
 * GET /api/v1/profile/overview   来源 / 年龄 / 人群 / 标签 聚合画像
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/profile")
public class ProfileController {

    private final VisitorProfileService profileService;

    public ProfileController(VisitorProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping("/overview")
    @PreAuthorize("hasAuthority('profile:view')")
    public Result<VisitorProfileService.ProfileOverview> overview() {
        return Result.ok(profileService.overview());
    }
}
