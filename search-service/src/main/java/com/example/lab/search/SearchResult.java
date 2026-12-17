package com.example.lab.search;

import java.util.List;

public record SearchResult(List<Product> items, long total, int page, int size) {
}
