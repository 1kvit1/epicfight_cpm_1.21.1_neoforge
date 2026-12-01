package com.kvit.efcpm.compat;

import com.tom.cpm.shared.model.render.BatchedBuffers;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Скиннинг вершин CPM-модели по костям Epic Fight.
 * Каждая часть тела получает Binding (верхняя и нижняя матрица + линия сгиба), вершины пересчитываются
 * при выводе в буфер CPM.
 */
public final class CpmSkinning {
    private CpmSkinning() {
    }

    /** Преобразование координат модели CPM/ванили в пространство Epic Fight: сдвиг на 1.5 и отражение по X, Y. */
    static Matrix4f modelToEpic() {
        return new Matrix4f().translation(0.0F, 1.5F, 0.0F).scale(-1.0F, -1.0F, 1.0F);
    }

    public static Matrix4f toModelDelta(Matrix4f matrix) {
        return modelToEpic().mul(matrix).mul(modelToEpic());
    }

    public static <V> BatchedBuffers.BufferOutput<V> wrap(BatchedBuffers.BufferOutput<V> target, Binding binding) {
        return wrap(target, () -> binding);
    }

    public static <V> BatchedBuffers.BufferOutput<V> wrap(BatchedBuffers.BufferOutput<V> target, Supplier<Binding> source) {
        return new BatchedBuffers.BufferOutput<V>() {
            private final List<Vertex> quad = new ArrayList<>(4);
            private Binding binding;
            private V currentBuffer;

            @Override
            public void push(V buffer, float x, float y, float z, float r, float g, float b, float a,
                             float u, float v, float nx, float ny, float nz) {
                if (binding == null) {
                    binding = source.get();
                }
                if (currentBuffer != buffer && !quad.isEmpty()) {
                    flushPartial();
                }
                currentBuffer = buffer;
                Vector3f offset = binding.offset;
                quad.add(new Vertex(x - offset.x, y - offset.y, z - offset.z, r, g, b, a, u, v, nx, ny, nz));
                if (quad.size() == 4) {
                    for (Vertex vertex : binding.deformQuad(quad)) {
                        emit(vertex);
                    }
                    quad.clear();
                }
            }

            private void emit(Vertex v) {
                target.push(currentBuffer, v.x(), v.y(), v.z(), v.r(), v.g(), v.b(), v.a(), v.u(), v.v(), v.nx(), v.ny(), v.nz());
            }

            private void flushPartial() {
                for (Vertex vertex : quad) {
                    emit(binding.transform(vertex));
                }
                quad.clear();
            }

            @Override
            public void finish(V buffer) {
                flushPartial();
                target.finish(buffer);
            }
        };
    }

    public record Vertex(float x, float y, float z, float r, float g, float b, float a,
                         float u, float v, float nx, float ny, float nz) {
        Vertex lerp(Vertex other, float t) {
            return new Vertex(
                    x + (other.x - x) * t, y + (other.y - y) * t, z + (other.z - z) * t,
                    r + (other.r - r) * t, g + (other.g - g) * t, b + (other.b - b) * t, a + (other.a - a) * t,
                    u + (other.u - u) * t, v + (other.v - v) * t,
                    nx + (other.nx - nx) * t, ny + (other.ny - ny) * t, nz + (other.nz - nz) * t);
        }
    }

    /** Привязка одной части тела к паре костей: upper действует выше линии сгиба hinge, lower ниже, между ними плавный переход. */
    public static final class Binding {
        private final Matrix4f upper;
        private final Matrix4f lower;
        private final Matrix3f upperNormal;
        private final Matrix3f lowerNormal;
        private final float hinge;
        private final float blendRadius;
        private final Matrix3f parent;
        final Vector3f offset;
        private final Vector3f attach;

        public Binding(Matrix4f upper, Matrix4f lower, float hinge, float blendRadius) {
            this(upper, lower, hinge, blendRadius, new Matrix3f(), new Vector3f());
        }

        private Binding(Matrix4f upper, Matrix4f lower, float hinge, float blendRadius, Matrix3f parent, Vector3f offset) {
            this.upper = new Matrix4f(upper);
            this.lower = new Matrix4f(lower);
            this.upperNormal = new Matrix3f(upper).invert().transpose();
            this.lowerNormal = new Matrix3f(lower).invert().transpose();
            this.hinge = hinge;
            this.blendRadius = blendRadius;
            this.parent = new Matrix3f(parent);
            this.offset = new Vector3f(offset);
            this.attach = this.parent.transform(new Vector3f(offset));
        }

        public static Binding rigid(Matrix4f matrix) {
            return new Binding(matrix, matrix, 0.0F, 0.0F);
        }

        public Binding withParent(Matrix3f newParent) {
            return new Binding(upper, lower, hinge, blendRadius, newParent, offset);
        }

        public Binding withOffset(Vector3f newOffset) {
            if (newOffset.lengthSquared() < 1.0E-10F) {
                return this;
            }
            return new Binding(upper, lower, hinge, blendRadius, parent, newOffset);
        }

        Vertex transform(Vertex v) {
            float t = blendRadius <= 0.0F ? 0.0F
                    : Math.max(0.0F, Math.min(1.0F, (v.y() - hinge + blendRadius) / (2.0F * blendRadius)));
            Vector3f pos = upper.transformPosition(new Vector3f(v.x(), v.y(), v.z()));
            Vector3f nrm = upperNormal.transform(new Vector3f(v.nx(), v.ny(), v.nz()));
            if (t > 0.0F) {
                pos.lerp(lower.transformPosition(new Vector3f(v.x(), v.y(), v.z())), t);
                nrm.lerp(lowerNormal.transform(new Vector3f(v.nx(), v.ny(), v.nz())), t);
            }
            if (nrm.lengthSquared() > 1.0E-10F) {
                nrm.normalize();
            }
            pos.add(attach);
            return new Vertex(pos.x, pos.y, pos.z, v.r(), v.g(), v.b(), v.a(), v.u(), v.v(), nrm.x, nrm.y, nrm.z);
        }

        /** Если четырёхугольник пересекает зону сгиба, режем его по границам зоны, иначе просто преобразуем. */
        List<Vertex> deformQuad(List<Vertex> quad) {
            float min = Float.POSITIVE_INFINITY;
            float max = Float.NEGATIVE_INFINITY;
            for (Vertex v : quad) {
                min = Math.min(min, v.y());
                max = Math.max(max, v.y());
            }
            if (blendRadius <= 0.0F || max <= hinge - blendRadius || min >= hinge + blendRadius) {
                return quad.stream().map(this::transform).toList();
            }
            List<Vertex> out = new ArrayList<>();
            float lo = hinge - blendRadius;
            float hi = hinge + blendRadius;
            emitPolygon(clip(quad, lo, false), out);
            emitPolygon(clip(clip(quad, lo, true), hi, false), out);
            emitPolygon(clip(quad, hi, true), out);
            return out;
        }

        private void emitPolygon(List<Vertex> poly, List<Vertex> out) {
            if (poly.size() < 3) {
                return;
            }
            if (poly.size() == 4) {
                for (Vertex v : poly) {
                    out.add(transform(v));
                }
                return;
            }
            for (int i = 1; i + 1 < poly.size(); i++) {
                out.add(transform(poly.get(0)));
                out.add(transform(poly.get(i)));
                Vertex last = transform(poly.get(i + 1));
                out.add(last);
                out.add(last);
            }
        }

        /** Отсечение многоугольника плоскостью y = plane (Сазерленд-Ходжмен). */
        private static List<Vertex> clip(List<Vertex> poly, float plane, boolean keepAbove) {
            if (poly.isEmpty()) {
                return poly;
            }
            List<Vertex> result = new ArrayList<>();
            Vertex prev = poly.get(poly.size() - 1);
            boolean prevInside = keepAbove ? prev.y() >= plane : prev.y() <= plane;
            for (Vertex cur : poly) {
                boolean curInside = keepAbove ? cur.y() >= plane : cur.y() <= plane;
                if (curInside != prevInside) {
                    float t = (plane - prev.y()) / (cur.y() - prev.y());
                    result.add(prev.lerp(cur, t));
                }
                if (curInside) {
                    result.add(cur);
                }
                prev = cur;
                prevInside = curInside;
            }
            return result;
        }
    }
}
