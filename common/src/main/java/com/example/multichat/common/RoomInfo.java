package com.example.multichat.common;

public class RoomInfo {
    private String room;
    private int count;

    public RoomInfo() {
    }

    public RoomInfo(String room, int count) {
        this.room = room;
        this.count = count;
    }

    public String getRoom() {
        return room;
    }

    public void setRoom(String room) {
        this.room = room;
    }

    public int getCount() {
        return count;
    }

    public void setCount(int count) {
        this.count = count;
    }
}
