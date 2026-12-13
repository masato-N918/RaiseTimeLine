package com.example.raisetimeline.post;

/** 新着件数のスナップショットに持つ、投稿 id と投稿者の id の組。 */
public record LatestPost(long id, long authorId) {}
