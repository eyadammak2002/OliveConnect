from app import image_types_allowed


def test_supported_image_types() -> None:
    assert "image/jpeg" in image_types_allowed()
    assert "image/png" in image_types_allowed()
