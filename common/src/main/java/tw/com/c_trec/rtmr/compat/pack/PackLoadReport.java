package tw.com.c_trec.rtmr.compat.pack;

import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.cfg.IConfigWithType;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Port-only diagnostics: summary of the model pack load (resource sets per {@link ResourceType}, broken down by
 * sub type) and the errors the load/construct threads ran into. Printed by {@code /rtm packs} and logged once
 * when loading finishes. Does not take part in loading itself.
 */
public final class PackLoadReport {
	private static final List<String> ERRORS = Collections.synchronizedList(new ArrayList<>());
	/** skipped models by "pack/model" (an integrated server may construct the same sets again) */
	private static final Map<String, Failure> FAILED_MODELS = Collections.synchronizedMap(new LinkedHashMap<>());
	private static final Pattern IN_ARCHIVE = Pattern.compile("(?i)^(.*?\\.(?:zip|jar))[\\\\/](.*)$");

	/** a model set that failed to construct and was skipped (user decision 2026-11-11: listed in the log, noticed on join) */
	public record Failure(String pack, String file, String model, String type, String reason) {
	}

	private PackLoadReport() {
	}

	/** port: incremented when a pack reload (AppleExtended PackReloader) starts a new model load; the join notice is per load */
	private static volatile int loadGeneration;

	/** a pack reload starts: errors and skipped models of the previous load no longer apply */
	public static void resetForReload() {
		ERRORS.clear();
		FAILED_MODELS.clear();
		++loadGeneration;
	}

	public static int getLoadGeneration() {
		return loadGeneration;
	}

	/** records a skipped model for {@link #logFailures()} and the join notice; the stack trace is logged by {@link #error} */
	public static void failedModel(String model, String type, File source, Throwable t) {
		String pack = "?";
		String file = "";
		if (source != null) {
			Matcher m = IN_ARCHIVE.matcher(source.getPath());
			if (m.matches()) {
				pack = new File(m.group(1)).getName();
				file = m.group(2).replace('\\', '/');
			} else {
				File parent = source.getParentFile();
				pack = parent == null ? source.getPath() : parent.getPath();
				file = source.getName();
			}
		}
		StringBuilder reason = new StringBuilder();
		for (Throwable c = t; c != null; c = c.getCause() == c ? null : c.getCause()) {
			if (c instanceof com.anatawa12.fixRtm.rtm.modelpack.init.ModelConstructingException && c.getCause() != null) {
				continue; // only wraps the real error with the model name, which is listed anyway
			}
			if (reason.length() > 0) {
				reason.append(" <- ");
			}
			reason.append(c.getClass().getSimpleName());
			if (c.getMessage() != null) {
				reason.append(": ").append(c.getMessage());
			}
		}
		FAILED_MODELS.putIfAbsent(pack + "/" + model, new Failure(pack, file, model, type, reason.toString()));
	}

	public static List<Failure> getFailedModels() {
		synchronized (FAILED_MODELS) {
			return new ArrayList<>(FAILED_MODELS.values());
		}
	}

	public static int failedPackCount() {
		return (int) getFailedModels().stream().map(Failure::pack).distinct().count();
	}

	/** the complete list of skipped models grouped by pack file, logged when the model loading finishes */
	public static List<String> failureLines() {
		List<Failure> failures = getFailedModels();
		List<String> lines = new ArrayList<>();
		if (failures.isEmpty()) {
			return lines;
		}
		Map<String, List<Failure>> byPack = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		for (Failure f : failures) {
			byPack.computeIfAbsent(f.pack(), k -> new ArrayList<>()).add(f);
		}
		lines.add("===== RTM 列車包載入不完全 / model packs loaded incompletely =====");
		lines.add(String.format("%d 個模型無法載入（%d 個追加包），已略過，其他模型照常可用 / %d model(s) in %d pack(s) failed and were skipped:",
				failures.size(), byPack.size(), failures.size(), byPack.size()));
		for (Map.Entry<String, List<Failure>> e : byPack.entrySet()) {
			lines.add(String.format("[%s] %d 個模型 / model(s)", e.getKey(), e.getValue().size()));
			for (Failure f : e.getValue()) {
				lines.add(String.format("  - %s (%s)  %s", f.model(), f.type(), f.file()));
				lines.add("      原因 / cause: " + f.reason());
			}
		}
		lines.add("完整錯誤堆疊在上方的「[ModelPack] Constructing model ... failed」/ full stack traces above");
		lines.add("===== end =====");
		return lines;
	}

	public static void logFailures() {
		for (String s : failureLines()) {
			RTMCore.LOGGER.warn(s);
		}
	}

	public static void error(String stage, Throwable t) {
		StringBuilder sb = new StringBuilder(stage).append(": ").append(t);
		for (Throwable c = t.getCause(); c != null && c != c.getCause(); c = c.getCause()) {
			sb.append(" <- ").append(c);
		}
		ERRORS.add(sb.toString());
		RTMCore.LOGGER.error("[ModelPack] {} failed", stage, t);
	}

	public static List<String> getErrors() {
		synchronized (ERRORS) {
			return new ArrayList<>(ERRORS);
		}
	}

	public static List<String> summaryLines() {
		ModelPackManager mpm = ModelPackManager.INSTANCE;
		List<String> lines = new ArrayList<>();
		lines.add(String.format("RTM model packs: loaded=%s, constructed=%s, pack files=%d",
				mpm.modelLoaded, mpm.modelConstructed, com.anatawa12.fixRtm.io.FIXFileLoader.INSTANCE.getAllModelPacks().size()));
		Map<String, Map<String, Integer>> byType = new TreeMap<>();
		int total = 0;
		mpm.modelSetMapLock.readLock().lock();
		try {
			for (Map.Entry<ResourceType, Map<String, ResourceSet>> e : mpm.allModelSetMap.entrySet()) {
				Map<String, Integer> sub = byType.computeIfAbsent(e.getKey().name, k -> new TreeMap<>());
				for (ResourceSet set : e.getValue().values()) {
					String subType = set.getConfig() instanceof IConfigWithType
							? String.valueOf(((IConfigWithType) set.getConfig()).getSubType()) : "";
					sub.merge(subType, 1, Integer::sum);
					++total;
				}
			}
		} finally {
			mpm.modelSetMapLock.readLock().unlock();
		}
		for (Map.Entry<String, Map<String, Integer>> e : byType.entrySet()) {
			int count = e.getValue().values().stream().mapToInt(Integer::intValue).sum();
			StringBuilder sb = new StringBuilder(String.format("  %-16s %5d", e.getKey(), count));
			if (e.getValue().size() > 1 || (e.getValue().size() == 1 && !e.getValue().containsKey(""))) {
				sb.append("  ").append(e.getValue());
			}
			lines.add(sb.toString());
		}
		lines.add(String.format("  %-16s %5d", "total", total));
		List<String> errors = getErrors();
		lines.add("Load errors: " + errors.size());
		for (String s : errors) {
			lines.add("  " + s);
		}
		return lines;
	}

	public static void logSummary() {
		for (String s : summaryLines()) {
			RTMCore.LOGGER.info(s);
		}
		logFailures();
	}
}
