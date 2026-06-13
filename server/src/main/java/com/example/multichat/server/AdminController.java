package com.example.multichat.server;

import com.example.multichat.common.RoomInfo;
import com.example.multichat.common.RoomMemberInfo;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdminController {
    private final RoomRegistry roomRegistry;

    public AdminController(RoomRegistry roomRegistry) {
        this.roomRegistry = roomRegistry;
    }

    @GetMapping("/admin/rooms")
    public List<RoomInfo> rooms() {
        return roomRegistry.getRoomInfo();
    }

    @GetMapping("/admin/rooms/{room}/members")
    public List<RoomMemberInfo> members(@PathVariable String room) {
        return roomRegistry.getMembers(room, "");
    }
}
