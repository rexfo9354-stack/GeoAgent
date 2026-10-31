package org.mag.spatial.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class MagGisTypeCatalogVo {

    private int categories;
    private int total;
    private int demo;
    private List<String> restrictObjTypes = new ArrayList<>();
    private List<Category> catalog = new ArrayList<>();

    @Data
    public static class Category {
        private String id;
        private String name;
        private String icon;
        private List<TypeItem> types = new ArrayList<>();
    }

    @Data
    public static class TypeItem {
        private String objType;
        private String label;
        private String geom;
        private boolean demo;
        private String color;
        private int instanceCount;
    }
}
