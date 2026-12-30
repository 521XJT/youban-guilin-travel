package com.guilin.tourism.common.api;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

/**
 * 统一分页结构。
 */
public class PageResult<T> implements Serializable {

    private long total;
    private long pages;
    private long current;
    private long size;
    private List<T> records;

    public PageResult() {
        this.records = Collections.emptyList();
    }

    public PageResult(long total, long pages, long current, long size, List<T> records) {
        this.total = total;
        this.pages = pages;
        this.current = current;
        this.size = size;
        this.records = records == null ? Collections.emptyList() : records;
    }

    public static <T> PageResult<T> of(long total, long current, long size, List<T> records) {
        long pages = size <= 0 ? 0 : (total + size - 1) / size;
        return new PageResult<>(total, pages, current, size, records);
    }

    public static <T> PageResult<T> empty(long current, long size) {
        return new PageResult<>(0, 0, current, size, Collections.emptyList());
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public long getPages() {
        return pages;
    }

    public void setPages(long pages) {
        this.pages = pages;
    }

    public long getCurrent() {
        return current;
    }

    public void setCurrent(long current) {
        this.current = current;
    }

    public long getSize() {
        return size;
    }

    public void setSize(long size) {
        this.size = size;
    }

    public List<T> getRecords() {
        return records;
    }

    public void setRecords(List<T> records) {
        this.records = records;
    }
}
