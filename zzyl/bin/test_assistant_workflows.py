import json
import unittest

from assistant_workflows import TOOLS, tool_parameters, workflow


class AssistantWorkflowsTest(unittest.TestCase):
    def test_six_read_only_tools(self):
        self.assertEqual(set(TOOLS), {"basic", "health", "reservations", "tasks", "alerts", "contracts"})
        for key in ("tasks", "alerts", "contracts"):
            self.assertIn("全部", tool_parameters(key)[0]["description"])

    def test_only_business_field_is_generated_by_model(self):
        for action, (_, _, key, *_rest) in TOOLS.items():
            with self.subTest(action=action):
                data = workflow(action)["workflow"]
                self.assertEqual([v["name"] for v in tool_parameters(action)], [key])
                graph = data["graph"]
                nodes = [n["data"] for n in graph["nodes"]]
                self.assertEqual([n["type"] for n in nodes], ["start", "http-request", "llm", "end"])
                self.assertEqual([v["variable"] for v in nodes[0]["variables"]], [key])
                self.assertEqual([(e["source"], e["target"]) for e in graph["edges"]],
                                 [("1", "2"), ("2", "3"), ("3", "4")])
                self.assertEqual(nodes[3]["outputs"][0]["value_selector"], ["3", "text"])
                self.assertIn("{{#2.body#}}", nodes[2]["prompt_template"][1]["text"])

    def test_credentials_are_blank_and_subject_is_a_system_variable(self):
        for action in TOOLS:
            with self.subTest(action=action):
                data = workflow(action, "https://example.org/prod-api/")["workflow"]
                token, = data["environment_variables"]
                self.assertEqual((token["name"], token["value_type"], token["value"]), ("QIXUN_TOKEN", "secret", ""))
                node = data["graph"]["nodes"][1]["data"]
                self.assertEqual(node["url"], "https://example.org/prod-api/nursing/assistant/tools/" + action)
                self.assertIn("Accept:application/json", node["headers"])
                self.assertIn("X-Qixun-User:{{#sys.user_id#}}", node["headers"])
                auth = node["authorization"]
                self.assertEqual(auth["type"], "api-key")
                self.assertEqual(auth["config"]["header"], "X-Qixun-Token")
                self.assertEqual(auth["config"]["api_key"], "{{#env.QIXUN_TOKEN#}}")
                key = TOOLS[action][2]
                self.assertEqual(json.loads(node["body"]["data"][0]["value"]), {key: "{{#1." + key + "#}}"})


if __name__ == "__main__":
    unittest.main()
