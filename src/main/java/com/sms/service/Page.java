package com.sms.service;

import java.util.List;
import java.util.function.Function;

/**
 * One page of a larger result (used for the paginated table).
 *
 * @param items      items on this page
 * @param pageIndex  0-based page index
 * @param pageSize   maximum items per page
 * @param totalItems total number of items across all pages
 * @param <T>        item type
 */
public record Page<T>(List<T> items, int pageIndex, int pageSize, long totalItems) {

    /**
     * Validating constructor; copies the item list.
     */
    public Page {
        if (pageIndex < 0 || pageSize < 1 || totalItems < 0) {
            throw new IllegalArgumentException("Invalid page parameters");
        }
        items = List.copyOf(items);
    }

    /**
     * Total number of pages (at least 1, so an empty result still shows "page 1 of 1").
     *
     * @return page count
     */
    public int totalPages() {
        return (int) Math.max(1, (totalItems + pageSize - 1) / pageSize);
    }

    /**
     * Tells whether a next page exists.
     *
     * @return {@code true} if there are more pages
     */
    public boolean hasNext() {
        return pageIndex + 1 < totalPages();
    }

    /**
     * Tells whether a previous page exists.
     *
     * @return {@code true} if this is not the first page
     */
    public boolean hasPrevious() {
        return pageIndex > 0;
    }

    /**
     * Transforms the items, keeping the paging information.
     *
     * @param mapper item mapper
     * @param <R>    new item type
     * @return the mapped page
     */
    public <R> Page<R> map(Function<? super T, ? extends R> mapper) {
        return new Page<>(items.stream().<R>map(mapper).toList(), pageIndex, pageSize, totalItems);
    }
}
