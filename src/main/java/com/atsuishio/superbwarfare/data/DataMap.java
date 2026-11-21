package com.atsuishio.superbwarfare.data;

import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

// read-only custom data map
public class DataMap<T> extends HashMap<String, T> {
    private final String directory;
    private final Map<String, DataLoader.GeneralData<?>> loadedData;

    DataMap(String directory, Map<String, DataLoader.GeneralData<?>> loadedData) {
        this.directory = directory;
        this.loadedData = loadedData;
    }

    private DataLoader.GeneralData<?> entry() {
        return this.loadedData.get(directory);
    }

    @Override
    public int size() {
        if (!this.loadedData.containsKey(directory)) return 0;
        return entry().getDataMap().size();
    }

    @Override
    public boolean isEmpty() {
        if (!this.loadedData.containsKey(directory)) return true;
        return entry().getDataMap().isEmpty();
    }

    @Override
    @SuppressWarnings("unchecked")
    public T get(Object key) {
        if (!this.loadedData.containsKey(directory)) return null;
        return (T) entry().getDataMap().get(key);
    }

    @Override
    public T getOrDefault(Object key, T defaultValue) {
        var value = get(key);
        return value == null ? defaultValue : value;
    }

    public T getOrElseGet(Object key, Supplier<T> supplier) {
        var value = get(key);
        return value == null ? supplier.get() : value;
    }

    @Override
    public boolean containsKey(Object key) {
        if (!this.loadedData.containsKey(directory)) return false;
        return entry().getDataMap().containsKey(key);
    }

    @Override
    @SuppressWarnings("unchecked")
    public T put(String key, T value) {
        DataLoader.GeneralData<?> data = entry();
        T prev = (T) data.getDataMap().put(key, value);
        data.invalidateSerializedCache();
        return prev;
    }

    @Override
    public void putAll(Map<? extends String, ? extends T> m) {
        DataLoader.GeneralData<?> data = entry();
        data.getDataMap().putAll(m);
        data.invalidateSerializedCache();
    }

    @Override
    @SuppressWarnings("unchecked")
    public T putIfAbsent(String key, T value) {
        DataLoader.GeneralData<?> data = entry();
        boolean absent = data.getDataMap().get(key) == null;
        T prev = (T) data.getDataMap().putIfAbsent(key, value);
        if (absent) {
            data.invalidateSerializedCache();
        }
        return prev;
    }

    @Override
    @SuppressWarnings("unchecked")
    public T remove(Object key) {
        DataLoader.GeneralData<?> data = entry();
        boolean hadKey = data.getDataMap().containsKey(key);
        T prev = (T) data.getDataMap().remove(key);
        if (hadKey) {
            data.invalidateSerializedCache();
        }
        return prev;
    }

    @Override
    public boolean remove(Object key, Object value) {
        DataLoader.GeneralData<?> data = entry();
        boolean removed = data.getDataMap().remove(key, value);
        if (removed) {
            data.invalidateSerializedCache();
        }
        return removed;
    }

    @Override
    public boolean replace(String key, T oldValue, T newValue) {
        DataLoader.GeneralData<?> data = entry();
        boolean replaced = data.getDataMap().replace(key, oldValue, newValue);
        if (replaced) {
            data.invalidateSerializedCache();
        }
        return replaced;
    }

    @Override
    @SuppressWarnings("unchecked")
    public T replace(String key, T value) {
        DataLoader.GeneralData<?> data = entry();
        boolean hadKey = data.getDataMap().containsKey(key);
        T prev = (T) data.getDataMap().replace(key, value);
        if (hadKey) {
            data.invalidateSerializedCache();
        }
        return prev;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void replaceAll(BiFunction<? super String, ? super T, ? extends T> function) {
        Objects.requireNonNull(function);
        DataLoader.GeneralData<?> data = entry();
        data.getDataMap().replaceAll((k, v) -> function.apply(k, (T) v));
        data.invalidateSerializedCache();
    }

    @Override
    @SuppressWarnings("unchecked")
    public T computeIfAbsent(String key, Function<? super String, ? extends T> mappingFunction) {
        Objects.requireNonNull(mappingFunction);
        DataLoader.GeneralData<?> data = entry();
        boolean[] computed = {false};
        T result =
                (T)
                        data.getDataMap()
                                .computeIfAbsent(
                                        key,
                                        k -> {
                                            computed[0] = true;
                                            return mappingFunction.apply(k);
                                        });
        if (computed[0] && result != null) {
            data.invalidateSerializedCache();
        }
        return result;
    }

    @Override
    @SuppressWarnings("unchecked")
    public T computeIfPresent(
            String key, BiFunction<? super String, ? super T, ? extends T> remappingFunction) {
        Objects.requireNonNull(remappingFunction);
        DataLoader.GeneralData<?> data = entry();
        boolean[] invoked = {false};
        T result =
                (T)
                        data.getDataMap()
                                .computeIfPresent(
                                        key,
                                        (k, v) -> {
                                            invoked[0] = true;
                                            return remappingFunction.apply(k, (T) v);
                                        });
        if (invoked[0]) {
            data.invalidateSerializedCache();
        }
        return result;
    }

    @Override
    @SuppressWarnings("unchecked")
    public T compute(
            String key, BiFunction<? super String, ? super T, ? extends T> remappingFunction) {
        Objects.requireNonNull(remappingFunction);
        DataLoader.GeneralData<?> data = entry();
        boolean hadKey = data.getDataMap().containsKey(key);
        T result = (T) data.getDataMap().compute(key, (k, v) -> remappingFunction.apply(k, (T) v));
        if (hadKey || result != null) {
            data.invalidateSerializedCache();
        }
        return result;
    }

    @Override
    @SuppressWarnings("unchecked")
    public T merge(
            String key, T value, BiFunction<? super T, ? super T, ? extends T> remappingFunction) {
        Objects.requireNonNull(remappingFunction);
        Objects.requireNonNull(value);
        DataLoader.GeneralData<?> data = entry();
        T result =
                (T)
                        data.getDataMap()
                                .merge(
                                        key,
                                        value,
                                        (oldVal, newVal) ->
                                                remappingFunction.apply((T) oldVal, (T) newVal));
        data.invalidateSerializedCache();
        return result;
    }

    @Override
    public void clear() {
        DataLoader.GeneralData<?> data = entry();
        data.getDataMap().clear();
        data.invalidateSerializedCache();
    }

    @Override
    public boolean containsValue(Object value) {
        if (!this.loadedData.containsKey(directory)) return false;
        return entry().getDataMap().containsValue(value);
    }

    @Override
    public @NotNull Set<String> keySet() {
        if (!this.loadedData.containsKey(directory)) return Set.of();
        DataLoader.GeneralData<?> data = entry();
        Set<String> backing = data.getDataMap().keySet();
        return new AbstractSet<>() {
            @Override
            public @NotNull Iterator<String> iterator() {
                Iterator<String> delegate = backing.iterator();
                return new Iterator<>() {
                    @Override
                    public boolean hasNext() {
                        return delegate.hasNext();
                    }

                    @Override
                    public String next() {
                        return delegate.next();
                    }

                    @Override
                    public void remove() {
                        delegate.remove();
                        data.invalidateSerializedCache();
                    }
                };
            }

            @Override
            public int size() {
                return backing.size();
            }

            @Override
            public boolean contains(Object o) {
                return backing.contains(o);
            }

            @Override
            public boolean remove(Object o) {
                boolean removed = backing.remove(o);
                if (removed) {
                    data.invalidateSerializedCache();
                }
                return removed;
            }

            @Override
            public void clear() {
                backing.clear();
                data.invalidateSerializedCache();
            }
        };
    }

    @Override
    @SuppressWarnings("unchecked")
    public @NotNull Collection<T> values() {
        if (!this.loadedData.containsKey(directory)) return Set.of();
        return entry().getDataMap().values().stream().map(v -> (T) v).toList();
    }

    @Override
    @SuppressWarnings("unchecked")
    public @NotNull Set<Entry<String, T>> entrySet() {
        if (!this.loadedData.containsKey(directory)) return Set.of();
        return entry().getDataMap().entrySet().stream()
                .map(e -> new SimpleImmutableEntry<>(e.getKey(), (T) e.getValue()))
                .collect(Collectors.toCollection(HashSet::new));
    }
}
