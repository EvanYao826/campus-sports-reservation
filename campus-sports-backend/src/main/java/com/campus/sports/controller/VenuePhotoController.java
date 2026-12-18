package com.campus.sports.controller;

import com.campus.sports.mapper.VenueSettingsMapper;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class VenuePhotoController {
    private final VenueSettingsMapper settings;

    public VenuePhotoController(VenueSettingsMapper settings) {
        this.settings = settings;
    }

    @GetMapping(value = "/api/venue-photos/{key}", produces = MediaType.IMAGE_JPEG_VALUE)
    ResponseEntity<byte[]> photo(@PathVariable String key) {
        var photo = settings.photo(key);
        if (photo == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().cacheControl(CacheControl.noCache()).body(photo.content());
    }
}
