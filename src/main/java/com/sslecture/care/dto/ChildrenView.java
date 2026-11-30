package com.sslecture.care.dto;

import java.util.List;

public record ChildrenView(String parentUsername, List<String> children) {}
