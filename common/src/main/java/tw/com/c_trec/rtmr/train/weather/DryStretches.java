package tw.com.c_trec.rtmr.train.weather;

import java.util.Arrays;

/** the parts of a line that are under a roof, in order and apart from each other; 0 is where the line begins, 1 its end */
final class DryStretches {
    /** parts closer than this are one */
    private static final double GAP = 1.0E-6D;

    private double[] from = new double[4], to = new double[4];
    private int count;

    void clear() {
        this.count = 0;
    }

    int count() {
        return this.count;
    }

    double from(int i) {
        return this.from[i];
    }

    double to(int i) {
        return this.to[i];
    }

    void add(double start, double end) {
        int first = 0;
        while (first < this.count && this.to[first] < start - GAP) ++first;
        int next = first;
        while (next < this.count && this.from[next] <= end + GAP) {
            start = Math.min(start, this.from[next]);
            end = Math.max(end, this.to[next]);
            ++next;
        }
        if (next == first && this.count == this.from.length) {
            this.from = Arrays.copyOf(this.from, 2 * this.count);
            this.to = Arrays.copyOf(this.to, 2 * this.count);
        }
        System.arraycopy(this.from, next, this.from, first + 1, this.count - next);
        System.arraycopy(this.to, next, this.to, first + 1, this.count - next);
        this.from[first] = start;
        this.to[first] = end;
        this.count += first + 1 - next;
    }

    void addAll(DryStretches other) {
        for (int i = 0; i < other.count; ++i) this.add(other.from[i], other.to[i]);
    }

    /** the ends of the parts differ by less than {@code difference} */
    boolean isLike(DryStretches other, double difference) {
        if (this.count != other.count) return false;
        for (int i = 0; i < this.count; ++i) {
            if (Math.abs(this.from[i] - other.from[i]) >= difference || Math.abs(this.to[i] - other.to[i]) >= difference) return false;
        }
        return true;
    }
}
