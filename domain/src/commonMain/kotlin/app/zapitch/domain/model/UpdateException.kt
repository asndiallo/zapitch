package app.zapitch.domain.model

/** Why an update didn't happen. */
public sealed class UpdateException(
    message: String,
) : Exception(message) {
    public class Unreachable : UpdateException("releases unreachable")

    public class UnexpectedResponse : UpdateException("unexpected release")

    /** The download isn't the file that was published. */
    public class Corrupt : UpdateException("download doesn't match")

    /** Android only updates an app with one signed by the same key, so a build of one's own can't take a release. */
    public class SignedByOther : UpdateException("signed by another key")

    /** This TV already has a later build, or one that isn't Zapitch. */
    public class NotNewer : UpdateException("not newer")

    /** The TV must first allow Zapitch to install apps. */
    public class NotAllowed : UpdateException("installs not allowed")

    /** The person said no on the TV's confirmation. */
    public class Declined : UpdateException("declined")

    public class Failed : UpdateException("install failed")
}
