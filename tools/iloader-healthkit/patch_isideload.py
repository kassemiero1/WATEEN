"""Patch isideload 0.5.2 so apps that use Apple Health get the HealthKit capability
switched on for their App ID. The provisioning profile then carries the HealthKit
entitlement, which isideload already copies into the signature."""
import sys, pathlib

root = pathlib.Path(sys.argv[1])

def edit(rel, old, new):
    p = root / rel
    s = p.read_text()
    if s.count(old) != 1:
        sys.exit(f"patch anchor not found exactly once in {rel}: {old[:60]!r}")
    p.write_text(s.replace(old, new))

# 1. New API call on the App ID (same endpoint isideload uses for the memory limit).
edit("src/dev/app_ids.rs",
"    async fn add_increased_memory_limit(",
r'''    async fn add_healthkit(
        &mut self,
        team: &DeveloperTeam,
        app_id: &AppId,
    ) -> Result<(), Report> {
        // Legacy developer-services feature flag for HealthKit.
        let legacy = self
            .developer_session()
            .update_app_id(team, app_id, plist!(dict { "HK421J6T7P": true }), None)
            .await;
        if legacy.is_ok() {
            return Ok(());
        }

        let dev_session = self.developer_session();
        let mut headers = dev_session
            .get_headers()
            .await
            .context("Failed to get anisette headers")?;
        headers.insert("Content-Type", HeaderValue::from_static("application/vnd.api+json"));
        headers.insert("Accept", HeaderValue::from_static("application/vnd.api+json"));
        dev_session
            .get_grandslam_client()
            .patch(&format!(
                "https://developerservices2.apple.com/services/v1/bundleIds/{}",
                app_id.app_id_id
            ))?
            .headers(headers)
            .body(format!(
                "{{\"data\":{{\"relationships\":{{\"bundleIdCapabilities\":{{\"data\":[{{\"relationships\":{{\"capability\":{{\"data\":{{\"id\":\"HEALTHKIT\",\"type\":\"capabilities\"}}}}}},\"type\":\"bundleIdCapabilities\",\"attributes\":{{\"settings\":[],\"enabled\":true}}}}]}}}},\"id\":\"{}\",\"attributes\":{{\"hasExclusiveManagedCapabilities\":false,\"teamId\":\"{}\",\"bundleType\":\"bundle\",\"identifier\":\"{}\",\"seedId\":\"{}\",\"name\":\"{}\"}},\"type\":\"bundleIds\"}}}}",
                app_id.app_id_id, team.team_id, app_id.identifier, team.team_id, app_id.name
            ))
            .send()
            .await
            .context("Failed to request HealthKit capability")?
            .error_for_status()
            .context("Apple refused the HealthKit capability")?;
        Ok(())
    }

    async fn add_increased_memory_limit(''')

# 2. Call it for the main app when the app declares Health usage.
edit("src/sideload/sideloader.rs",
"        for app_id in app_ids.iter_mut() {\n            app_id\n                .ensure_group_feature(",
"""        let wants_healthkit = app
            .bundle
            .app_info
            .contains_key("NSHealthShareUsageDescription");

        for app_id in app_ids.iter_mut() {
            if wants_healthkit && app_id.identifier == main_app_id_str {
                match self.dev_session.add_healthkit(&team, app_id).await {
                    Ok(_) => info!("HealthKit capability enabled for {}", app_id.identifier),
                    Err(e) => tracing::warn!("Could not enable HealthKit: {:?}", e),
                }
            }

            app_id
                .ensure_group_feature(""")
print("isideload patched")
